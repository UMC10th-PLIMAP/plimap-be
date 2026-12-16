package com.example.plimap.domain.notification.service.command.impl;

import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.notification.repository.NotificationPushAdmissionRepository;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository.Attempt;
import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import com.example.plimap.domain.notification.service.NotificationPushAdmissionPolicy;
import com.example.plimap.domain.notification.service.NotificationPushAdmissionPolicy.Decision;
import com.example.plimap.domain.notification.service.command.NotificationPushAdmissionCommandService;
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

    @Override
    public Attempt prepare(Long outboxId, Long deliveryId, UUID lease) {
        Long memberId = deliveries.findRecipient(outboxId).orElse(null);
        if (memberId == null) {
            return null;
        }
        // 선점 트랜잭션은 이미 끝났다. 회원 -> Outbox -> Delivery 순서이며 PIN 락은 추가하지 않는다.
        members.lock(List.of(memberId));
        if (!deliveries.lockLease(outboxId, lease)) {
            return null;
        }
        if (!deliveries.isEligible(outboxId)) {
            deliveries.cancel(outboxId);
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

        Instant now = time.currentTime();
        LocalDate date = policy.quotaDate(now);
        boolean admittedToday = admissions.exists(memberId, outboxId, date);
        boolean admittedBefore = admittedToday || admissions.existsForOutbox(memberId, outboxId);
        boolean requiresDailyAdmission = policy.requiresDailyAdmission(admittedToday, admittedBefore);
        Instant pinNext = "PIN_LIKED".equals(attempt.getType()) && !admittedBefore
                ? admissions.findPinNextAllowedAt(memberId, attempt.getPinId()).orElse(null) : null;
        Decision decision = policy.evaluate(admittedToday, admittedBefore,
                requiresDailyAdmission ? admissions.count(memberId, date) : 0, attempt.getType(), pinNext, now);
        if (decision != Decision.ALLOWED) {
            // 종료/이월 정책은 미확정이다. 데이터와 기존 상태를 보존하고 자동 선점만 중단한다.
            deliveries.parkAdmission(outboxId, lease, decision.name(), now);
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
        return attempt;
    }

    @Override
    public void deleteExpiredHistoryBatch() {
        Instant now = time.currentTime();
        LocalDate cutoff = policy.historyCutoff(now);
        var history = admissions.findExpiredHistory(cutoff, now);
        var gates = admissions.findExpiredGates(now);
        if (history.isEmpty() && gates.isEmpty()) {
            return;
        }
        members.lock(Stream.concat(history.stream().map(row -> row.memberId()),
                gates.stream().map(row -> row.memberId())).toList());
        // 회원 락 이후 조건을 다시 검사하므로 방금 갱신된 슬롯이나 진행 중 할당을 삭제하지 않는다.
        history.forEach(key -> admissions.deleteHistory(key, cutoff, now));
        gates.forEach(key -> admissions.deleteGate(key, now));
    }
}
