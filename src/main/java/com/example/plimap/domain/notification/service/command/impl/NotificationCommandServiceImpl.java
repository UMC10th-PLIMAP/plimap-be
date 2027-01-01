package com.example.plimap.domain.notification.service.command.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.notification.converter.NotificationConverter;
import com.example.plimap.domain.notification.dto.response.NotificationResponse;
import com.example.plimap.domain.notification.entity.Notification;
import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import com.example.plimap.domain.notification.repository.NotificationRepository;
import com.example.plimap.domain.notification.repository.NotificationLifecycleRepository;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushOutboxService;
import com.example.plimap.domain.notification.service.command.TodaySongReactionNotificationService;
import com.example.plimap.domain.notification.sse.NotificationEmitterRegistry;
import com.example.plimap.domain.notification.service.NotificationRetentionPolicy;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 알림 생성은 {@code @TransactionalEventListener(phase = AFTER_COMMIT)}에서 호출되므로,
 * 원본 트랜잭션이 이미 커밋된 뒤에도 독립적으로 커밋되도록 항상 REQUIRES_NEW로 실행한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.REQUIRES_NEW)
public class NotificationCommandServiceImpl implements NotificationCommandService {

    private final NotificationRepository notificationRepository;
    private final MemberQueryService memberQueryService;
    private final PinQueryService pinQueryService;
    private final NotificationEmitterRegistry notificationEmitterRegistry;
    private final ProfileImageStorage profileImageStorage;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final Duration REFOLLOW_WINDOW = Duration.ofHours(24);

    private final NotificationPushOutboxService pushOutbox;
    private final NotificationLifecycleRepository lifecycle;
    private final MemberInteractionLock memberInteractionLock;
    private final NotificationTimeRepository timeRepository;
    private final TodaySongReactionNotificationService reactionNotifications;

    @Override
    public void createFollowNotification(Long recipientId, Long actorId, UUID eventId) {
        if (recipientId.equals(actorId)) {
            return;
        }

        memberInteractionLock.lock(List.of(recipientId, actorId));
        var followedAt = lifecycle.consumeFollow(recipientId, actorId, eventId);
        if (followedAt.isEmpty() || lifecycle.isBlocked(recipientId, actorId)) {
            return;
        }
        Member recipient = memberQueryService.getMemberById(recipientId);
        Member actor = memberQueryService.getMemberById(actorId);
        if (!isEligible(recipient, actor)) {
            return;
        }

        Instant cutoff = NotificationRetentionPolicy.cutoff(timeRepository.currentTime());
        var recentUnfollow = lifecycle.findFollowHistory(recipientId, actorId)
                .filter(history -> withinRefollowWindow(history.unfollowedAt(), followedAt.get()));
        if (recentUnfollow.isPresent() && recentUnfollow.get().notificationId() != null) {
            Long notificationId = recentUnfollow.get().notificationId();
            if (notificationRepository.findById(notificationId)
                    .filter(notification -> notification.getWithdrawnAt() == null && notification.getCreatedAt().isAfter(cutoff)).isPresent()) {
                return;
            }
            lifecycle.deleteWithdrawnFollow(notificationId, recipientId, actorId);
        }
        Notification saved = notificationRepository.save(Notification.create(recipient, actor, null, NotificationType.FOLLOW));
        if (recentUnfollow.isEmpty()) {
            enqueue(saved, actorId, eventId, followedAt.get());
        }
        pushAfterCommit(saved);
    }

    @Override
    public void createPinCreatedNotifications(Long pinId, Long authorId) {
        Pin pin = pinQueryService.getActivePin(pinId);
        List<Long> participants = new java.util.ArrayList<>(
                memberQueryService.findAllFollowers(authorId).stream().map(Member::getId).toList());
        participants.add(authorId);
        memberInteractionLock.lock(participants);
        if (!lifecycle.lockVisiblePin(pinId)) {
            return;
        }
        initializePlaceAndTrack(pin);
        Member author = memberQueryService.getActiveMember(authorId);
        List<Member> followers = memberQueryService.findAllFollowers(authorId);
        followers = followers.stream().filter(member -> participants.contains(member.getId())).toList();
        Set<Long> suppressed = lifecycle.findSuppressedPinRecipients(
                followers.stream().map(Member::getId).toList(), authorId, pin.getCreatedAt());

        List<Notification> notifications = followers.stream()
                .filter(follower -> !follower.getId().equals(authorId))
                .filter(follower -> !suppressed.contains(follower.getId()))
                .map(follower -> Notification.create(follower, author, pin, NotificationType.PIN_CREATED))
                .toList();

        List<Notification> saved = notificationRepository.saveAll(notifications);
        pushAfterCommit(saved);
    }

    @Override
    public void createPinLikedNotification(Long recipientId, Long actorId, Long pinId, UUID eventId) {
        if (recipientId.equals(actorId)) {
            return;
        }

        memberInteractionLock.lock(List.of(recipientId, actorId));
        if (!lifecycle.lockVisiblePin(pinId)) {
            return;
        }
        var likedAt = lifecycle.consumeLike(pinId, actorId, eventId);
        if (likedAt.isEmpty() || lifecycle.isBlocked(recipientId, actorId)) {
            return;
        }
        Member recipient = memberQueryService.getMemberById(recipientId);
        Member actor = memberQueryService.getMemberById(actorId);
        if (!isEligible(recipient, actor)) {
            return;
        }
        Instant occurredAt = likedAt.get();
        Long groupId = lifecycle.addLike(recipientId, actorId, pinId, occurredAt.atZone(KST).toLocalDate(), occurredAt);
        Notification group = notificationRepository.findById(groupId).orElseThrow();
        initializePlaceAndTrack(group.getPin());
        Hibernate.initialize(group.getActor());
        enqueue(group, actorId, eventId, occurredAt);
        pushAfterCommit(group);
    }

    static boolean withinRefollowWindow(Instant unfollowedAt, Instant followedAt) {
        return !followedAt.isBefore(unfollowedAt) && !followedAt.isAfter(unfollowedAt.plus(REFOLLOW_WINDOW));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void createSaveNotification(Long recipientId, Long actorId, Long pinId, int step, UUID eventId) {
        Member recipient = memberQueryService.getMemberById(recipientId);
        Member actor = step == 1 ? memberQueryService.getMemberById(actorId) : null;
        if (!canReceiveInApp(recipient)
                || (actor != null && (!isEligible(recipient, actor) || lifecycle.isBlocked(recipientId, actorId)))) {
            return;
        }
        Pin pin = pinQueryService.getActivePin(pinId);
        initializePlaceAndTrack(pin);
        Notification notification = step == 1
                ? Notification.create(recipient, actor, pin, NotificationType.PIN_SAVED)
                : Notification.create(recipient, null, pin, NotificationType.PIN_SAVE_MILESTONE, step);
        Notification saved = notificationRepository.save(notification);
        enqueue(saved, actor == null ? null : actorId, eventId, timeRepository.currentTime());
        pushAfterCommit(saved);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void withdrawFirstSave(Long recipientId, Long actorId, Long pinId) {
        lifecycle.withdrawFirstSave(recipientId, actorId, pinId);
        pushOutbox.cancelActivity(recipientId, actorId, NotificationChannelPolicy.PIN_SAVED, pinId);
    }

    @Override
    @Transactional(readOnly = true, propagation = Propagation.MANDATORY)
    public boolean hasFirstSaveToWithdraw(Long placeId, Long actorId) {
        return lifecycle.hasFirstSaveToWithdraw(placeId, actorId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void createServiceNotification(Member recipient, NotificationType type) {
        if (NotificationChannelPolicy.forInAppType(type).createsPushCandidate() || type == NotificationType.PIN_CREATED) {
            throw new IllegalArgumentException("소식 알림 유형이 필요합니다.");
        }
        if (canReceiveInApp(recipient)) {
            pushAfterCommit(notificationRepository.save(Notification.create(recipient, null, null, type)));
        }
    }

    private boolean isEligible(Member recipient, Member actor) {
        return actor.getDeletedAt() == null && actor.getStatus() == MemberStatus.ACTIVE
                && canReceiveInApp(recipient);
    }

    private boolean canReceiveInApp(Member recipient) {
        return recipient.getDeletedAt() == null
                && (recipient.getStatus() == MemberStatus.ACTIVE || recipient.getStatus() == MemberStatus.SUSPENDED);
    }

    private void enqueue(Notification notification, Long actorId, UUID eventId, Instant occurredAt) {
        var policy = NotificationChannelPolicy.forInAppType(notification.getType());
        if (notification.getRecipient().getStatus() != MemberStatus.ACTIVE || !pushOutbox.isCandidateEnabled(policy)) {
            return;
        }
        Long recipientId = notification.getRecipient().getId();
        String key = policy.name() + ":" + eventId + ":" + recipientId;
        Long pinId = notification.getPin() == null ? null : notification.getPin().getId();
        if (pushOutbox.enqueue(key, eventId, policy, recipientId, actorId, pinId, occurredAt)) {
            pushOutbox.attachNotification(key, notification.getId());
        }
    }

    @Override
    // 클래스 레벨 REQUIRES_NEW를 오버라이드: 탈퇴 트랜잭션에 참여해야 이후 단계가 실패했을 때 함께 롤백된다.
    @Transactional
    public void deleteByMemberId(Long memberId) {
        lifecycle.removeMemberContributions(memberId);
        reactionNotifications.removeMemberContributions(memberId);
        notificationRepository.deleteByMemberId(memberId);
    }

    @Override
    @Transactional
    public void deleteByPinIds(List<Long> pinIds) {
        if (pinIds.isEmpty()) {
            return;
        }
        pushOutbox.cancelByPinIds(pinIds);
        notificationRepository.deleteByPinIdIn(pinIds);
    }

    private void pushAfterCommit(Notification notification) {
        pushAfterCommit(List.of(notification));
    }

    private void pushAfterCommit(List<Notification> notifications) {
        if (notifications.isEmpty()) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            sendIfNotExpired(notifications);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                sendIfNotExpired(notifications);
            }
        });
    }

    private void sendIfNotExpired(List<Notification> notifications) {
        Instant cutoff = NotificationRetentionPolicy.cutoff(timeRepository.currentTime());
        for (Notification notification : notifications) {
            if (notification.getCreatedAt().isAfter(cutoff)) {
                notificationEmitterRegistry.sendToMember(notification.getRecipient().getId(), "notification", toItem(notification));
            }
        }
    }

    // pushAfterCommit()의 afterCommit() 콜백은 원 트랜잭션 커밋 후(세션 종료 후) 실행되므로,
    // toItem()에서 pin.getPlace()/getPlaceTrack().getTrack()을 지연 로딩하면
    // LazyInitializationException이 발생한다. 세션이 살아있는 지금 미리 초기화해 둔다.
    private void initializePlaceAndTrack(Pin pin) {
        Hibernate.initialize(pin.getPlace());
        Hibernate.initialize(pin.getPlaceTrack());
        Hibernate.initialize(pin.getPlaceTrack().getTrack());
    }

    private NotificationResponse.Item toItem(Notification notification) {
        Member actor = notification.getActor();
        if (actor == null) {
            return NotificationConverter.toItem(notification, null, false, false);
        }
        Long recipientId = notification.getRecipient().getId();
        Long actorId = actor.getId();
        String actorProfileImageUrl = profileImageStorage.getPublicUrlOrNull(actor.getProfileImageObjectKey());
        boolean isFollowing = memberQueryService.isFollowing(recipientId, actorId);
        boolean isFollowingViewer = memberQueryService.isFollowing(actorId, recipientId);
        return NotificationConverter.toItem(notification, actorProfileImageUrl, isFollowing, isFollowingViewer);
    }
}
