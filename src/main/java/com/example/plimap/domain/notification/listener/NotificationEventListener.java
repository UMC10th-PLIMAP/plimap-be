package com.example.plimap.domain.notification.listener;

import com.example.plimap.domain.member.event.MemberFollowedEvent;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.pin.event.PinCreatedEvent;
import com.example.plimap.domain.pin.event.PinLikedEvent;
import com.example.plimap.global.apiPayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventListener {

    private final NotificationCommandService notificationCommandService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleMemberFollowed(MemberFollowedEvent event) {
        createSkippingDeletedTargets(() ->
                notificationCommandService.createFollowNotification(event.followingId(), event.followerId(), event.eventId()));
    }

    @Async("notificationTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePinCreated(PinCreatedEvent event) {
        createSkippingDeletedTargets(() -> {
            try {
                notificationCommandService.createPinCreatedNotifications(event.pinId(), event.authorId());
            } catch (DataIntegrityViolationException exception) {
                // 팔로워를 조회한 뒤 한 명이 탈퇴하면 그 FK 위반으로 팔로워 전체의 알림이 롤백된다.
                // 다시 조회하면 탈퇴한 팔로워는 빠지므로 한 번만 재시도한다.
                // ponytail: 재시도 1회, 그 사이 또 탈퇴하면 이번 핀 알림은 건너뛴다. 잦아지면 팔로워 조회에 FOR SHARE 잠금.
                notificationCommandService.createPinCreatedNotifications(event.pinId(), event.authorId());
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePinLiked(PinLikedEvent event) {
        createSkippingDeletedTargets(() ->
                notificationCommandService.createPinLikedNotification(
                        event.pinOwnerId(), event.likerId(), event.pinId(), event.eventId()));
    }

    // 원 트랜잭션 커밋 후 알림을 만들기 전에 핀이 삭제되거나 회원이 탈퇴할 수 있다. 조회 단계에서 대상이 없으면
    // 도메인 예외(NOT_FOUND)가, 저장 직전에 하드 삭제되면 FK 위반이 난다. 둘 다 만들 알림이 없는 것이므로 건너뛴다.
    // 잡지 않으면 동기 리스너의 예외가 이미 커밋된 원 요청(팔로우·좋아요)의 응답까지 실패로 만든다.
    private void createSkippingDeletedTargets(Runnable create) {
        try {
            create.run();
        } catch (BusinessException | DataIntegrityViolationException exception) {
            log.info("알림 트랜잭션을 완료하지 못함: {}", exception.getClass().getSimpleName());
        }
    }
}
