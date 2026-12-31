package com.example.plimap.domain.notification.listener;

import com.example.plimap.domain.member.event.MemberSuspendedEvent;
import com.example.plimap.domain.member.event.MembersBlockedEvent;
import com.example.plimap.domain.member.event.MemberUnfollowedEvent;
import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.repository.NotificationLifecycleRepository;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushOutboxService;
import com.example.plimap.domain.notification.service.command.TodaySongReactionNotificationService;
import com.example.plimap.domain.pin.event.PinHiddenByReportsEvent;
import com.example.plimap.domain.pin.event.PinLikeCancelledEvent;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class NotificationLifecycleListener {

    private final NotificationLifecycleRepository lifecycle;
    private final NotificationCommandService notifications;
    private final NotificationPushOutboxService outbox;
    private final TodaySongReactionNotificationService reactionNotifications;

    // 취소 및 숨김은 원본 상태 변경과 함께 커밋되어야 이후 등록 이벤트를 잘못 취소하지 않는다.
    @EventListener
    public void handleLikeCancelled(PinLikeCancelledEvent event) {
        lifecycle.cancelLike(event.pinOwnerId(), event.likerId(), event.pinId());
        outbox.cancelActivity(event.pinOwnerId(), event.likerId(), NotificationChannelPolicy.PIN_LIKED, event.pinId());
    }

    @EventListener
    public void handleUnfollowed(MemberUnfollowedEvent event) {
        lifecycle.unfollow(event.followingId(), event.followerId());
        outbox.cancelActivity(event.followingId(), event.followerId(), NotificationChannelPolicy.FOLLOW, null);
    }

    @EventListener
    public void handleBlocked(MembersBlockedEvent event) {
        lifecycle.block(event.blockerId(), event.blockedId());
        // 반응 알림 집계를 먼저 잠가 탈퇴 정리와 같은 순서로 알림·발송 후보를 갱신한다.
        reactionNotifications.onBlock(event);
        outbox.cancelBetween(event.blockerId(), event.blockedId());
    }

    @EventListener
    public void handlePinHidden(PinHiddenByReportsEvent event) {
        lifecycle.invalidatePinEvents(event.pinId());
        notifications.deleteByPinIds(List.of(event.pinId()));
    }

    @EventListener
    public void handleMemberSuspended(MemberSuspendedEvent event) {
        outbox.cancelOrdinaryForMember(event.memberId());
    }
}
