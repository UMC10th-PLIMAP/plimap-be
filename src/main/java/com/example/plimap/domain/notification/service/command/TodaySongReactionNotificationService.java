package com.example.plimap.domain.notification.service.command;

import com.example.plimap.domain.member.event.MembersBlockedEvent;
import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import com.example.plimap.domain.notification.repository.TodaySongReactionNoticeRepository;
import com.example.plimap.domain.notification.repository.TodaySongReactionNoticeRepository.Target;
import com.example.plimap.domain.todaysong.event.TodaySongDeletedEvent;
import com.example.plimap.domain.todaysong.event.TodaySongReactionChangedEvent;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TodaySongReactionNotificationService {
    private final TodaySongReactionNoticeRepository notices;
    private final NotificationTimeRepository time;
    private final NotificationPushOutboxService outbox;
    private final MemberInteractionLock members;
    private final Duration wait;
    private final List<Integer> tiers;

    public TodaySongReactionNotificationService(TodaySongReactionNoticeRepository notices,
            NotificationTimeRepository time,
            NotificationPushOutboxService outbox, MemberInteractionLock members,
            @Value("${plimap.notification.today-song-reaction.wait:2m}") Duration wait,
            @Value("${plimap.notification.today-song-reaction.tiers:5,10,20}") List<Integer> tiers) {
        if (wait.compareTo(Duration.ofMinutes(1)) < 0 || wait.compareTo(Duration.ofMinutes(3)) > 0
                || tiers.isEmpty() || tiers.stream().anyMatch(tier -> tier <= 1)) {
            throw new IllegalArgumentException("오늘의 곡 알림 설정이 올바르지 않습니다.");
        }
        this.notices = notices;
        this.time = time;
        this.outbox = outbox;
        this.members = members;
        this.wait = wait;
        this.tiers = tiers.stream().distinct().sorted().toList();
    }

    // 집계·인앱 항목·발송 후보를 반응 저장과 함께 커밋한다. FCM 전송은 기존 워커가 담당한다.
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onReaction(TodaySongReactionChangedEvent event) {
        Long songId = event.todaySongId();
        if (event.newReactor()) {
            notices.initialize(songId);
        }
        var notice = notices.lock(songId).orElse(null);
        if (notice == null) {
            return;
        }
        var summary = notices.summarize(songId, event.ownerId());
        if (!event.newReactor()) {
            if (event.actorId().equals(summary.actorId())) {
                notices.refreshNotification(songId, summary);
            }
            return;
        }
        if (summary.count() == 0) {
            return;
        }
        Long notificationId = notices.upsertNotification(songId, event.ownerId(), summary, true);
        Instant now = time.currentTime();
        if (notice.lastTier() == 0) {
            notices.complete(songId, 1);
            if (!notices.hasPreviousReactor(songId, event.actorId())) {
                outbox.enqueueTodaySongReaction(songId, event.ownerId(), event.actorId(), notificationId, 1, now);
                return;
            }
        }
        if (!notice.pending() && notice.lastTier() < tiers.getLast()) {
            notices.startWindow(songId, now.plus(wait));
        }
    }

    @Transactional
    public void dispatch(Target target) {
        members.lock(List.of(target.ownerId()));
        Instant now = time.currentTime();
        notices.lockDue(target.songId(), now).ifPresent(pending -> {
            var summary = notices.summarize(target.songId(), target.ownerId());
            int tier = highestReached(summary.count());
            if (tier > pending.lastTier() && pending.notificationId() != null) {
                notices.refreshNotification(target.songId(), summary);
                outbox.enqueueTodaySongReaction(target.songId(), target.ownerId(), null, pending.notificationId(), tier, now);
                notices.complete(target.songId(), tier);
            } else {
                notices.complete(target.songId(), pending.lastTier());
            }
        });
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void onBlock(MembersBlockedEvent event) {
        for (Target target : notices.lockBetween(event.blockerId(), event.blockedId())) {
            notices.refreshNotification(target.songId(), notices.summarize(target.songId(), target.ownerId()));
        }
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onDeletion(TodaySongDeletedEvent event) {
        notices.lock(event.todaySongId()).ifPresent(notice -> notices.remove(event.todaySongId()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void removeMemberContributions(Long memberId) {
        for (Target target : notices.lockWithdrawalTargets(memberId)) {
            if (memberId.equals(target.ownerId())) {
                // 탈퇴자가 받은 알림은 기존 회원 탈퇴 정리에서 삭제한다.
                continue;
            }
            var summary = notices.summarize(target.songId(), target.ownerId(), memberId);
            if (summary.count() == 0) {
                notices.removeNotification(target.songId());
            } else {
                notices.refreshNotification(target.songId(), summary);
            }
        }
    }

    private int highestReached(int count) {
        return tiers.reversed().stream().filter(tier -> tier <= count).findFirst().orElse(0);
    }
}
