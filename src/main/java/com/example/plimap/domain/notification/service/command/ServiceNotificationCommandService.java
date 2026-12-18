package com.example.plimap.domain.notification.service.command;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.event.OnboardingCompletedEvent;
import com.example.plimap.domain.member.exception.MemberException;
import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.notification.repository.ServiceNotificationRepository;
import com.example.plimap.domain.notification.repository.ServiceNotificationRepository.ResolvedReport;
import com.example.plimap.domain.pin.event.PinCreatedEvent;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class ServiceNotificationCommandService {
    private final ServiceNotificationRepository repository;
    private final MemberInteractionLock memberLocks;
    private final MemberQueryService members;
    private final NotificationCommandService notifications;
    private final TransactionTemplate transactions;

    @Value("${plimap.notification.service-enabled:false}")
    private boolean enabled;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void handleOnboardingCompleted(OnboardingCompletedEvent event) {
        if (enabled && repository.enroll(event.memberId())) {
            create(event.memberId(), NotificationType.WELCOME);
        }
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void handlePinCreated(PinCreatedEvent event) {
        repository.recordFirstPin(event.authorId());
    }

    public void processBatch() {
        if (!enabled) {
            return;
        }
        for (Long memberId : repository.findDueReminders()) {
            process(() -> deliverReminder(memberId));
        }
        for (ResolvedReport report : repository.findPendingReports()) {
            process(() -> deliverReport(report));
        }
    }

    private void deliverReminder(Long memberId) {
        memberLocks.lock(List.of(memberId));
        if (repository.consumeReminder(memberId) && !repository.hasRegisteredPin(memberId)) {
            create(memberId, NotificationType.FIRST_PIN_REMINDER);
        }
    }

    private void deliverReport(ResolvedReport report) {
        memberLocks.lock(List.of(report.reporterId()));
        if (repository.consumeReport(report)) {
            create(report.reporterId(), NotificationType.REPORT_RESOLVED);
        }
    }

    private void create(Long memberId, NotificationType type) {
        Member member;
        try {
            member = members.getMemberById(memberId);
        } catch (MemberException exception) {
            // 신고 처리 이후 신고자가 탈퇴했을 수 있다.
            return;
        }
        notifications.createServiceNotification(member, type);
    }

    private void process(Runnable action) {
        try {
            transactions.executeWithoutResult(status -> action.run());
        } catch (RuntimeException exception) {
            log.warn("소식 알림 처리 실패. errorType={}", exception.getClass().getSimpleName());
        }
    }
}
