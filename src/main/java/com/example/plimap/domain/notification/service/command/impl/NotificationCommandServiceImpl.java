package com.example.plimap.domain.notification.service.command.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.notification.converter.NotificationConverter;
import com.example.plimap.domain.notification.dto.response.NotificationResponse;
import com.example.plimap.domain.notification.entity.Notification;
import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.notification.repository.NotificationRepository;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushOutboxService;
import com.example.plimap.domain.notification.sse.NotificationEmitterRegistry;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.util.List;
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
    private final NotificationPushOutboxService pushOutbox;

    @Override
    public void createFollowNotification(Long recipientId, Long actorId, UUID eventId) {
        if (recipientId.equals(actorId)) {
            return;
        }

        Member recipient = memberQueryService.getActiveMember(recipientId);
        Member actor = memberQueryService.getActiveMember(actorId);

        createActivityNotification(recipient, actor, null, NotificationType.FOLLOW, eventId);
    }

    @Override
    public void createPinCreatedNotifications(Long pinId, Long authorId) {
        Pin pin = pinQueryService.getActivePin(pinId);
        initializePlaceAndTrack(pin);
        Member author = memberQueryService.getActiveMember(authorId);
        List<Member> followers = memberQueryService.findAllFollowers(authorId);

        List<Notification> notifications = followers.stream()
                .filter(follower -> !follower.getId().equals(authorId))
                .map(follower -> Notification.create(follower, author, pin, NotificationType.PIN_CREATED))
                .toList();

        List<Notification> saved = notificationRepository.saveAll(notifications);
        saved.forEach(this::pushAfterCommit);
    }

    @Override
    public void createPinLikedNotification(Long recipientId, Long actorId, Long pinId, UUID eventId) {
        if (recipientId.equals(actorId)) {
            return;
        }

        Member recipient = memberQueryService.getActiveMember(recipientId);
        Member actor = memberQueryService.getActiveMember(actorId);
        Pin pin = pinQueryService.getActivePin(pinId);
        initializePlaceAndTrack(pin);

        createActivityNotification(recipient, actor, pin, NotificationType.PIN_LIKED, eventId);
    }

    private void createActivityNotification(Member recipient, Member actor, Pin pin,
                                            NotificationType type, UUID eventId) {
        NotificationChannelPolicy policy = NotificationChannelPolicy.forInAppType(type);
        boolean candidateEnabled = pushOutbox.isCandidateEnabled(policy);
        String key = policy.name() + ":" + eventId + ":" + recipient.getId();
        Long pinId = pin == null ? null : pin.getId();
        if (candidateEnabled && !pushOutbox.enqueue(key, eventId, policy, recipient.getId(), actor.getId(), pinId)) {
            return;
        }

        Notification saved = notificationRepository.save(Notification.create(recipient, actor, pin, type));
        if (candidateEnabled) {
            pushOutbox.attachNotification(key, saved.getId());
        }
        pushAfterCommit(saved);
    }

    @Override
    // 클래스 레벨 REQUIRES_NEW를 오버라이드: 탈퇴 트랜잭션에 참여해야 이후 단계가 실패했을 때 함께 롤백된다.
    @Transactional
    public void deleteByMemberId(Long memberId) {
        notificationRepository.deleteByMemberId(memberId);
    }

    @Override
    @Transactional
    public void deleteByPinIds(List<Long> pinIds) {
        if (pinIds.isEmpty()) {
            return;
        }
        notificationRepository.deleteByPinIdIn(pinIds);
    }

    private void pushAfterCommit(Notification notification) {
        Long recipientId = notification.getRecipient().getId();

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            notificationEmitterRegistry.sendToMember(
                    recipientId, "notification", toItem(notification));
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                notificationEmitterRegistry.sendToMember(
                        recipientId, "notification", toItem(notification));
            }
        });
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
        Long recipientId = notification.getRecipient().getId();
        Long actorId = notification.getActor().getId();
        String actorProfileImageUrl =
                profileImageStorage.getPublicUrlOrNull(notification.getActor().getProfileImageObjectKey());
        boolean isFollowing = memberQueryService.isFollowing(recipientId, actorId);
        boolean isFollowingViewer = memberQueryService.isFollowing(actorId, recipientId);
        return NotificationConverter.toItem(notification, actorProfileImageUrl, isFollowing, isFollowingViewer);
    }
}
