package com.example.plimap.domain.notification.service.command;

import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.repository.NotificationPushOutboxRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationPushOutboxService {

    private static final Duration CANDIDATE_LIFETIME = Duration.ofDays(1);

    private final NotificationPushOutboxRepository repository;
    private final Clock clock;
    private final boolean enabled;

    public NotificationPushOutboxService(
            NotificationPushOutboxRepository repository,
            Clock clock,
            @Value("${plimap.fcm.enabled:false}") boolean fcmEnabled,
            @Value("${plimap.fcm.outbox-enabled:false}") boolean outboxEnabled) {
        this.repository = repository;
        this.clock = clock;
        this.enabled = fcmEnabled && outboxEnabled;
    }

    public boolean isCandidateEnabled(NotificationChannelPolicy policy) {
        return enabled && policy.createsPushCandidate();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean enqueue(String key, UUID eventId, NotificationChannelPolicy policy,
                           Long recipientId, Long actorId, Long pinId) {
        if (!isCandidateEnabled(policy)) {
            return false;
        }

        Instant now = clock.instant();
        return repository.insertCandidate(recipientId, actorId, pinId, policy.name(), eventId,
                key, now, now.plus(CANDIDATE_LIFETIME)) == 1;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void attachNotification(String key, Long notificationId) {
        repository.attachNotification(key, notificationId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelActivity(Long recipient, Long actor, NotificationChannelPolicy policy, Long pinId) {
        repository.cancelActivity(recipient, actor, policy.name(), pinId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelBetween(Long first, Long second) {
        repository.cancelBetween(first, second);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelByPinIds(List<Long> pinIds) {
        repository.cancelByPinIds(pinIds);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelOrdinaryForMember(Long memberId) {
        repository.cancelOrdinaryForMember(memberId);
    }
}
