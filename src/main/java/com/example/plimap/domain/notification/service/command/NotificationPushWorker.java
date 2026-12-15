package com.example.plimap.domain.notification.service.command;

import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository.Attempt;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "plimap.fcm", name = {"enabled", "worker-enabled"}, havingValue = "true")
public class NotificationPushWorker {

    private final NotificationPushDeliveryRepository deliveries;
    private final FcmSendService sender;
    private final FcmSessionCommandService sessions;
    private final TransactionTemplate transactions;
    private final Clock clock;

    @Scheduled(scheduler = "fcmWorkerTaskScheduler", fixedDelayString = "${plimap.fcm.worker-delay-ms:5000}")
    public void poll() {
        // 한 번에 한 논리 작업을 처리해 다음 작업의 임대가 대기 중 만료되는 것을 방지한다.
        transactions.executeWithoutResult(status -> deliveries.expireBatch());
        UUID lease = UUID.randomUUID();
        Long id = transactions.execute(status -> deliveries.claim(lease).orElse(null));
        if (id == null) {
            return;
        }
        try {
            var due = transactions.execute(status -> {
                if (!deliveries.lockLease(id, lease)) {
                    return java.util.List.<Long>of();
                }
                if (!deliveries.isEligible(id)) {
                    deliveries.cancel(id);
                    return java.util.List.<Long>of();
                }
                deliveries.createDeliveries(id);
                return deliveries.dueDeliveries(id);
            });
            for (Long deliveryId : due) {
                Attempt attempt = transactions.execute(status -> {
                    if (!deliveries.lockLease(id, lease)) {
                        return null;
                    }
                    if (!deliveries.isEligible(id)) {
                        deliveries.cancel(id);
                        return null;
                    }
                    if (!deliveries.hasSendBudget(id, lease)) {
                        return null;
                    }
                    return deliveries.prepare(id, deliveryId).orElse(null);
                });
                if (attempt != null) {
                    send(id, deliveryId, lease, attempt);
                }
            }
            transactions.executeWithoutResult(status -> {
                if (deliveries.lockLease(id, lease)) {
                    deliveries.finish(id, lease);
                }
            });
        } catch (RuntimeException exception) {
            // DB/SDK 예외의 원문에는 SQL 파라미터나 토큰이 포함될 수 있다.
            log.warn("푸시 작업 처리 실패. outboxId={}, errorType={}", id, exception.getClass().getSimpleName());
            // 임대를 유지한다. 만료 후 다른 워커가 미완료 작업을 복구한다.
        }
    }

    private void send(Long outboxId, Long deliveryId, UUID lease, Attempt attempt) {
        String result = "ACCEPTED";
        String reason = null;
        int delay = 0;
        try {
            sender.send(attempt.getToken(), "PLIMAP",
                    attempt.getType().equals("FOLLOW") ? "새로운 팔로우 소식이 도착했어요." : "내 핀에 새로운 좋아요가 도착했어요.",
                    payload(attempt));
        } catch (FcmSendFailure failure) {
            reason = failure.getReason().name();
            boolean retryable = failure.getReason() == FcmSendFailure.Reason.INTERNAL
                    || failure.getReason() == FcmSendFailure.Reason.UNAVAILABLE
                    || failure.getReason() == FcmSendFailure.Reason.QUOTA_EXCEEDED;
            result = retryable && attempt.getAttempt() < 3 ? "RETRY" : "FAILED";
            delay = (failure.getReason() == FcmSendFailure.Reason.QUOTA_EXCEEDED ? 60 : 30)
                    * (1 << (attempt.getAttempt() - 1));
            if (failure.getRetryAfter() != null) {
                long seconds = java.time.Duration.between(clock.instant(), failure.getRetryAfter()).getSeconds() + 1;
                delay = (int) Math.max(delay, Math.min(Integer.MAX_VALUE, seconds));
            }
            if (failure.getReason() == FcmSendFailure.Reason.UNREGISTERED) {
                try {
                    sessions.deleteUnregistered(attempt.getSessionId(), attempt.getToken(), attempt.getRegistrationVersion());
                } catch (RuntimeException exception) {
                    log.warn("푸시 토큰 정리 실패. outboxId={}, deliveryId={}, errorType={}",
                            outboxId, deliveryId, exception.getClass().getSimpleName());
                }
            }
        } catch (RuntimeException exception) {
            // 알 수 없는 발송 오류는 원문을 저장하지 않고 종료한다.
            result = "FAILED";
            reason = "OTHER";
        }
        String deliveryStatus = result;
        String failureReason = reason;
        int delaySeconds = delay;
        transactions.executeWithoutResult(status -> {
            if (!deliveries.lockLease(outboxId, lease)) {
                return;
            }
            deliveries.record(deliveryId, deliveryStatus, failureReason, delaySeconds);
        });
    }

    private Map<String, String> payload(Attempt attempt) {
        Map<String, String> data = new HashMap<>();
        data.put("schemaVersion", "1");
        data.put("pushId", attempt.getOutboxId().toString());
        data.put("type", attempt.getType());
        data.put("sentAt", clock.instant().toString());
        data.put("landing", attempt.getType().equals("FOLLOW") ? "MEMBER_FEED" : "PIN_DETAIL");
        if (attempt.getNotificationId() != null) {
            data.put("notificationId", attempt.getNotificationId().toString());
        }
        if (attempt.getPinId() != null) {
            data.put("pinId", attempt.getPinId().toString());
        }
        if (attempt.getType().equals("FOLLOW")) {
            data.put("actorId", attempt.getActorId().toString());
        }
        return data;
    }
}
