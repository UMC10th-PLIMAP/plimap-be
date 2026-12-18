package com.example.plimap.domain.notification.service.command.impl;

import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.repository.NotificationPushAdmissionRepository;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository.Attempt;
import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import com.example.plimap.domain.notification.repository.NotificationPushNightRepository;
import com.example.plimap.domain.notification.service.NotificationPushNightPolicy;
import com.example.plimap.domain.notification.service.NotificationRetentionPolicy;
import com.example.plimap.domain.notification.service.NotificationPushAdmissionPolicy;
import com.example.plimap.domain.notification.service.NotificationPushAdmissionPolicy.Decision;
import com.example.plimap.domain.notification.service.command.NotificationPushAdmissionCommandService;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
public class NotificationPushAdmissionCommandServiceImpl implements NotificationPushAdmissionCommandService {
    private final NotificationPushDeliveryRepository deliveries;
    private final NotificationPushAdmissionRepository admissions;
    private final MemberInteractionLock members;
    private final NotificationTimeRepository time;
    private final NotificationPushAdmissionPolicy policy;
    private final NotificationPushNightRepository nights;

    @Override
    public boolean route(Long outboxId, UUID lease) {
        Long memberId = lockWork(outboxId, lease);
        return memberId != null && eligibleForDispatch(outboxId, memberId, time.currentTime());
    }

    private Long lockWork(Long outboxId, UUID lease) {
        Long memberId = deliveries.findRecipient(outboxId).orElse(null);
        if (memberId == null) {
            return null;
        }
        // 선점 트랜잭션 종료 후 회원 -> 원본 Outbox -> 묶음 Outbox 순서로 잠근다.
        members.lock(List.of(memberId));
        return deliveries.lockLease(outboxId, lease) ? memberId : null;
    }

    private boolean eligibleForDispatch(Long outboxId, Long memberId, Instant now) {
        var release = NotificationPushNightPolicy.releaseAt(now);
        if (release.isPresent()) {
            nights.findPending(outboxId, now).ifPresent(work -> {
                Instant morning = release.get();
                boolean mandatory = policy.isMandatory(work.type());
                boolean canJoin = !work.attempted() && NotificationChannelPolicy.valueOf(work.type()).joinsNightDigest();
                if (canJoin) {
                    if (!nights.attach(outboxId, memberId, now, morning, NotificationPushNightPolicy.deadline(morning, false))) {
                        deliveries.cancel(outboxId, now);
                    }
                } else {
                    Instant deadline = mandatory && !work.attempted()
                            ? NotificationPushNightPolicy.deadline(morning, true) : null;
                    nights.defer(outboxId, now, morning, deadline);
                }
            });
            return false;
        }
        if (!deliveries.isEligible(outboxId, now)) {
            deliveries.cancel(outboxId, now);
            return false;
        }
        return true;
    }

    @Override
    public Attempt prepare(Long outboxId, Long deliveryId, UUID lease) {
        Long memberId = lockWork(outboxId, lease);
        if (memberId == null) {
            return null;
        }
        Instant now = time.currentTime();
        if (!eligibleForDispatch(outboxId, memberId, now)) {
            return null;
        }
        if (!deliveries.hasSendBudget(outboxId, lease)) {
            return null;
        }
        Attempt attempt = deliveries.findAttempt(outboxId, deliveryId).orElse(null);
        if (attempt == null) {
            deliveries.rejectUnavailable(deliveryId);
            return null;
        }

        var content = attempt.getContent();
        if ("NIGHT_DIGEST".equals(attempt.getType())) {
            content = deliveries.digestContent(outboxId, memberId, now, NotificationRetentionPolicy.cutoff(now)).orElse(null);
            if (content == null) {
                deliveries.cancel(outboxId, now);
                return null;
            }
        }
        LocalDate date = policy.quotaDate(now);
        boolean admittedToday = admissions.exists(memberId, outboxId, date);
        boolean admittedBefore = admittedToday || admissions.existsForOutbox(memberId, outboxId);
        boolean requiresDailyAdmission = !policy.isMandatory(attempt.getType())
                && policy.requiresDailyAdmission(admittedToday, admittedBefore);
        Instant pinNext = "PIN_LIKED".equals(attempt.getType()) && !admittedBefore
                ? admissions.findPinNextAllowedAt(memberId, attempt.getPinId()).orElse(null) : null;
        Decision decision = policy.evaluate(admittedToday, admittedBefore,
                requiresDailyAdmission ? admissions.count(memberId, date) : 0, attempt.getType(), pinNext, now);
        if (decision != Decision.ALLOWED) {
            deliveries.suppressAdmission(outboxId, lease, decision.name(), now);
            return null;
        }
        if (!deliveries.hasSendBudget(outboxId, lease)) {
            return null;
        }
        if (requiresDailyAdmission) {
            admissions.insert(memberId, outboxId, date, now);
        }
        if (!admittedBefore && "PIN_LIKED".equals(attempt.getType())) {
            admissions.savePinGate(memberId, attempt.getPinId(), outboxId, policy.nextPinAllowedAt(now));
        }
        deliveries.markSending(deliveryId);
        return attempt.withContent(content, now);
    }

    @Override
    public void cleanupDigests() {
        nights.finishSourcesBatch();
    }

    @Override
    public void deleteExpiredHistoryBatch() {
        Instant now = time.currentTime();
        LocalDate cutoff = policy.historyCutoff(now);
        var history = admissions.findExpiredHistory(cutoff, now);
        var gates = admissions.findExpiredGates(now);
        Instant digestCutoff = now.minus(Duration.ofDays(30));
        var oldDigests = nights.findOldDigests(digestCutoff, now);
        var memberIds = Stream.of(history.stream().map(row -> row.memberId()),
                gates.stream().map(row -> row.memberId()), oldDigests.stream().map(row -> row.memberId()))
                .flatMap(ids -> ids).toList();
        if (memberIds.isEmpty()) {
            return;
        }
        members.lock(memberIds);
        // 회원 락 이후 조건을 다시 검사하므로 방금 갱신된 슬롯이나 진행 중 할당을 삭제하지 않는다.
        history.forEach(key -> admissions.deleteHistory(key, cutoff, now));
        gates.forEach(key -> admissions.deleteGate(key, now));
        oldDigests.forEach(key -> nights.deleteOldDigest(key, digestCutoff, now));
    }
}
