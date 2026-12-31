package com.example.plimap.domain.notification.service.command;

import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.repository.NotificationPushOutboxRepository;
import com.example.plimap.domain.notification.repository.NotificationSettingsRepository;
import com.example.plimap.domain.notification.repository.NotificationPushNightRepository;
import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import com.example.plimap.domain.notification.service.NotificationPushNightPolicy;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class NotificationPushOutboxService {

    private static final Duration CANDIDATE_LIFETIME = Duration.ofDays(1);

    private final NotificationPushOutboxRepository repository;
    private final NotificationTimeRepository time;
    private final NotificationPushNightRepository nights;
    private final boolean enabled;
    private final NotificationSettingsRepository settings;

    public NotificationPushOutboxService(
            NotificationPushOutboxRepository repository,
            NotificationTimeRepository time,
            NotificationPushNightRepository nights,
            NotificationSettingsRepository settings,
            @Value("${plimap.fcm.enabled:false}") boolean fcmEnabled,
            @Value("${plimap.fcm.outbox-enabled:false}") boolean outboxEnabled) {
        this.repository = repository;
        this.time = time;
        this.nights = nights;
        this.settings = settings;
        this.enabled = fcmEnabled && outboxEnabled;
    }

    public boolean isCandidateEnabled(NotificationChannelPolicy policy) {
        return enabled && policy.createsPushCandidate();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean enqueue(String key, UUID eventId, NotificationChannelPolicy policy,
                           Long recipientId, Long actorId, Long pinId) {
        return enqueue(key, eventId, policy, recipientId, actorId, pinId, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean enqueue(String key, UUID eventId, NotificationChannelPolicy policy,
                           Long recipientId, Long actorId, Long pinId, Instant occurredAt) {
        return enqueue(key, eventId, policy, recipientId, actorId, pinId, occurredAt, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueTodaySongReaction(Long songId, Long recipientId, Long actorId,
                                         Long notificationId, int tier, Instant occurredAt) {
        enqueue("TODAY_SONG_REACTION:" + songId + ":" + tier, UUID.randomUUID(),
                NotificationChannelPolicy.TODAY_SONG_REACTION, recipientId, actorId, null, occurredAt,
                new ReactionCandidate(notificationId, tier));
    }

    private boolean enqueue(String key, UUID eventId, NotificationChannelPolicy policy,
                            Long recipientId, Long actorId, Long pinId, Instant occurredAt,
                            ReactionCandidate reaction) {
        if (!isCandidateEnabled(policy)) {
            return false;
        }

        Instant now = time.currentTime();
        Instant eventTime = occurredAt == null ? now : occurredAt;
        boolean digestType = policy.joinsNightDigest();
        var release = NotificationPushNightPolicy.releaseAt(digestType ? eventTime : now);
        boolean aggregate = digestType && release.isPresent();
        if ((!aggregate || reaction != null) && !settings.allows(recipientId, policy, eventTime)) {
            return false;
        }

        boolean mandatoryNight = release.isPresent() && policy == NotificationChannelPolicy.SUSPENSION;
        Instant available = aggregate || mandatoryNight ? release.orElseThrow() : now;
        Instant expires = aggregate || mandatoryNight
                ? NotificationPushNightPolicy.deadline(available, mandatoryNight) : now.plus(CANDIDATE_LIFETIME);
        boolean inserted = (reaction == null
                ? repository.insertCandidate(recipientId, actorId, pinId, policy.name(), eventId,
                        key, available, expires, now)
                : repository.insertTodaySongCandidate(recipientId, actorId, reaction.notificationId(), reaction.tier(),
                        eventId, key, available, expires, now)) == 1;
        if (inserted && aggregate) {
            Long source = nights.findByKey(key).orElseThrow();
            if (!now.isBefore(expires) || !nights.attach(source, recipientId, now, available, expires)) {
                Instant endedAt = time.currentTime();
                boolean expired = !endedAt.isBefore(expires);
                repository.terminateCandidate(source, expired ? "EXPIRED" : "CANCELLED", endedAt);
                log.info("야간 푸시 후보 종료. outboxId={}, reason={}",
                        source, expired ? "NIGHT_DEADLINE" : "NIGHT_DIGEST_CLOSED");
            }
        }
        return inserted;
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

    private record ReactionCandidate(Long notificationId, int tier) {}
}
