package com.example.plimap.domain.notification.service.command;

import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository.Attempt;
import java.time.Instant;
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
    private final NotificationPushAdmissionCommandService admissions;

    @Scheduled(scheduler = "fcmWorkerTaskScheduler", fixedDelayString = "${plimap.fcm.worker-delay-ms:5000}")
    public void poll() {
        // 한 번에 한 논리 작업을 처리해 다음 작업의 임대가 대기 중 만료되는 것을 방지한다.
        transactions.executeWithoutResult(status -> deliveries.expireBatch());
        admissions.cleanupDigests();
        admissions.deleteExpiredHistoryBatch();
        UUID lease = UUID.randomUUID();
        Long id = transactions.execute(status -> deliveries.claim(lease).orElse(null));
        if (id == null) {
            return;
        }
        try {
            if (!admissions.route(id, lease)) {
                return;
            }
            var due = transactions.execute(status -> {
                if (!deliveries.lockLease(id, lease)) {
                    return java.util.List.<Long>of();
                }
                deliveries.createDeliveries(id);
                return deliveries.dueDeliveries(id);
            });
            for (Long deliveryId : due) {
                Attempt attempt = admissions.prepare(id, deliveryId, lease);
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
        Instant retryAfter = null;
        try {
            sender.send(attempt.getToken(), "PLIMAP",
                    body(attempt),
                    payload(attempt));
        } catch (FcmSendFailure failure) {
            reason = failure.getReason().name();
            boolean retryable = failure.getReason() == FcmSendFailure.Reason.INTERNAL
                    || failure.getReason() == FcmSendFailure.Reason.UNAVAILABLE
                    || failure.getReason() == FcmSendFailure.Reason.QUOTA_EXCEEDED;
            result = retryable && attempt.getAttempt() < 3 ? "RETRY" : "FAILED";
            delay = (failure.getReason() == FcmSendFailure.Reason.QUOTA_EXCEEDED ? 60 : 30)
                    * (1 << (attempt.getAttempt() - 1));
            delay = (int) Math.max(delay, Math.min(Integer.MAX_VALUE, failure.getRetryAfterSeconds()));
            retryAfter = failure.getRetryAfter();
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
        Instant retryAt = retryAfter;
        transactions.executeWithoutResult(status -> {
            if (!deliveries.lockLease(outboxId, lease)) {
                return;
            }
            deliveries.record(deliveryId, deliveryStatus, failureReason, delaySeconds, retryAt);
        });
    }

    private String body(Attempt attempt) {
        var content = attempt.getContent();
        return switch (content.type()) {
            case "FOLLOW" -> content.nickname() + "님이 나를 팔로우하기 시작했어요.";
            case "PIN_LIKED" -> content.nickname() + "님이 내 핀을 좋아해요. 🎵";
            case "PIN_SAVED" -> content.nickname() + "님이 내 핀을 저장했어요.";
            case "PIN_SAVE_MILESTONE" -> "내 핀을 " + content.saveCount() + "명이 저장했어요 📌";
            case "TODAY_SONG_REACTION" -> content.reactionTier() == 1
                    ? content.nickname() + "님이 내 오늘의 곡에 반응했어요."
                    : content.nickname() + "님 외 " + (content.count() - 1) + "명이 내 오늘의 곡에 반응했어요.";
            case "NIGHT_DIGEST" -> "밤사이 새 소식 " + content.count() + "개가 도착했어요.";
            case "SUSPENSION" -> "계정 이용 제한 안내가 도착했어요.";
            default -> throw new IllegalStateException("지원하지 않는 푸시 유형");
        };
    }

    private Map<String, String> payload(Attempt attempt) {
        var content = attempt.getContent();
        Map<String, String> data = new HashMap<>();
        data.put("schemaVersion", "1");
        data.put("pushId", attempt.getOutboxId().toString());
        data.put("type", content.type());
        data.put("sentAt", attempt.getPreparedAt().toString());
        data.put("landing", switch (content.type()) {
            case "FOLLOW" -> "MEMBER_FEED";
            case "PIN_LIKED", "PIN_SAVED", "PIN_SAVE_MILESTONE" -> "PIN_DETAIL";
            case "TODAY_SONG_REACTION" -> "TODAY_SONG_DETAIL";
            case "NIGHT_DIGEST" -> "NOTIFICATION_LIST";
            case "SUSPENSION" -> "APP_HOME";
            default -> throw new IllegalStateException("지원하지 않는 푸시 유형");
        });
        if (content.notificationId() != null) {
            data.put("notificationId", content.notificationId().toString());
        }
        if (content.pinId() != null) {
            data.put("pinId", content.pinId().toString());
        }
        if (content.todaySongId() != null) {
            data.put("todaySongId", content.todaySongId().toString());
        }
        if (content.type().equals("FOLLOW")) {
            data.put("actorId", content.actorId().toString());
        }
        if (content.type().equals("NIGHT_DIGEST")) {
            data.put("count", Long.toString(content.count()));
        }
        return data;
    }
}
