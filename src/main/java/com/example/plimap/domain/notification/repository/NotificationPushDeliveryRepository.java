package com.example.plimap.domain.notification.repository;

import com.example.plimap.global.visibility.Visibility;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationPushDeliveryRepository {
    private final JdbcClient jdbc;

    // 논리 작업은 취소 로직과 공유하는 PENDING 상태를 유지하며 임대 ID로 소유권을 구분한다.
    public Optional<Long> claim(UUID leaseId) {
        jdbc.sql("""
                UPDATE notification_push_delivery d SET status = 'CANCELLED', updated_at = clock_timestamp()
                FROM notification_push_outbox o
                WHERE o.id = d.outbox_id AND o.status IN ('CANCELLED','EXPIRED')
                  AND (d.status IN ('PENDING','RETRY') OR (d.status = 'SENDING' AND (o.lease_until IS NULL OR o.lease_until <= clock_timestamp())))
                """).update();
        return jdbc.sql("""
                WITH candidate AS (
                    SELECT id FROM notification_push_outbox
                    WHERE status = 'PENDING' AND admission_block_reason IS NULL AND digest_parent_id IS NULL
                      AND available_at <= clock_timestamp() AND expires_at > clock_timestamp()
                      AND (lease_until IS NULL OR lease_until <= clock_timestamp())
                    ORDER BY available_at, id FOR UPDATE SKIP LOCKED LIMIT 1
                )
                UPDATE notification_push_outbox o
                SET lease_id = :lease, lease_until = clock_timestamp() + interval '120 seconds',
                    updated_at = clock_timestamp()
                FROM candidate c WHERE o.id = c.id RETURNING o.id
                """).param("lease", leaseId).query(Long.class).optional();
    }

    public void expireBatch() {
        jdbc.sql("""
                WITH expired AS (
                    SELECT id FROM notification_push_outbox
                    WHERE status = 'PENDING' AND digest_parent_id IS NULL AND expires_at <= clock_timestamp()
                    ORDER BY expires_at, id FOR UPDATE SKIP LOCKED LIMIT 100
                )
                UPDATE notification_push_outbox o SET status = 'EXPIRED', updated_at = clock_timestamp()
                FROM expired e WHERE o.id = e.id
                """).update();
    }
    public boolean lockLease(Long id, UUID lease) {
        return jdbc.sql("""
                SELECT id FROM notification_push_outbox WHERE id = :id AND lease_id = :lease
                  AND lease_until > clock_timestamp() FOR UPDATE
                """).param("id", id).param("lease", lease).query(Long.class).optional().isPresent();
    }

    public boolean hasSendBudget(Long id, UUID lease) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM notification_push_outbox
                    WHERE id = :id AND lease_id = :lease
                      AND lease_until > clock_timestamp() + interval '30 seconds')
                """).param("id", id).param("lease", lease).query(Boolean.class).single();
    }

    // 발송 단계와 본문의 표시 대상·인원을 한 조회에서 판정한다.
    private static final String TODAY_SONG_CONTENT = """
            LEFT JOIN LATERAL (
                SELECT n.today_song_id, visible.member_id, visible.nickname, visible.actor_count
                FROM notification n
                JOIN today_song song ON song.id = n.today_song_id AND song.member_id = o.recipient_id
                JOIN LATERAL (
            """ + TodaySongReactionSummarySql.visibleReactions("song.id", "o.recipient_id") + """
                  AND (o.reaction_tier > 1 OR r.member_id = o.actor_id)
            """ + TodaySongReactionSummarySql.LATEST_REACTOR + """
                ) visible ON visible.actor_count >= o.reaction_tier
                WHERE o.type = 'TODAY_SONG_REACTION' AND n.id = o.notification_id
                  AND n.recipient_id = o.recipient_id AND n.withdrawn_at IS NULL AND song.deleted_at IS NULL
            ) reaction ON TRUE
            """;

    private static final String ELIGIBLE_ACTIVITY = """
            (o.type IN ('PIN_SAVE_MILESTONE','TODAY_SONG_REACTION') OR (actor.status = 'ACTIVE' AND actor.deleted_at IS NULL))
            AND NOT EXISTS (SELECT 1 FROM notification_settings settings WHERE settings.member_id = o.recipient_id
                AND ((o.type IN ('PIN_LIKED','PIN_SAVED','PIN_SAVE_MILESTONE') AND NOT settings.like_and_save_enabled)
                    OR (o.type = 'FOLLOW' AND NOT settings.follow_enabled)
                    OR (o.type = 'TODAY_SONG_REACTION' AND NOT settings.today_song_reaction_enabled)))
            AND NOT EXISTS (SELECT 1 FROM member_block b
                WHERE (b.blocker_id, b.blocked_id) IN
                      ((o.recipient_id, o.actor_id), (o.actor_id, o.recipient_id)))
            AND (
                (o.type = 'FOLLOW' AND EXISTS (SELECT 1 FROM member_follow f
                    WHERE f.follower_id = o.actor_id AND f.following_id = o.recipient_id))
                OR (o.type = 'PIN_LIKED' AND EXISTS (
                    SELECT 1 FROM pin p JOIN pin_like l ON l.pin_id = p.id
                    WHERE p.id = o.pin_id AND p.member_id = o.recipient_id
                      AND p.deleted_at IS NULL AND p.report_count < :threshold
                      AND l.member_id = o.actor_id))
                OR (o.type IN ('PIN_SAVED', 'PIN_SAVE_MILESTONE') AND EXISTS (
                    SELECT 1 FROM pin p JOIN place s ON s.id = p.place_id AND s.first_pin_id = p.id
                    JOIN pin_save_milestone m ON m.pin_id = p.id AND m.event_id = o.event_id
                    WHERE p.id = o.pin_id AND p.member_id = o.recipient_id AND p.deleted_at IS NULL
                      AND p.report_count < :threshold AND s.deleted_at IS NULL AND s.first_pin_state = 'ACTIVE'
                      AND ((o.type = 'PIN_SAVE_MILESTONE' AND m.step > 1 AND o.actor_id IS NULL)
                           OR (o.type = 'PIN_SAVED' AND m.step = 1 AND EXISTS (
                               SELECT 1 FROM place_bookmark b
                               WHERE b.place_id = s.id AND b.member_id = o.actor_id)))))
                OR (o.type = 'TODAY_SONG_REACTION' AND reaction.today_song_id IS NOT NULL)
            )
            """;

    public boolean isEligible(Long id, Instant now) {
        return jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM notification_push_outbox o
                    JOIN member receiver ON receiver.id = o.recipient_id
                    LEFT JOIN member actor ON actor.id = o.actor_id
                """ + TODAY_SONG_CONTENT + """
                    WHERE o.id = :id AND o.status = 'PENDING' AND o.admission_block_reason IS NULL
                      AND o.digest_parent_id IS NULL AND o.expires_at > :now
                      AND receiver.deleted_at IS NULL
                      AND (
                          (o.type = 'SUSPENSION' AND receiver.status = 'SUSPENDED' AND receiver.suspended_until > :now
                              AND EXISTS (SELECT 1 FROM notification_suspension_episode e
                                          WHERE e.member_id = receiver.id AND e.episode_id = o.event_id
                                            AND e.lifted_at IS NULL))
                          OR (o.type <> 'SUSPENSION' AND receiver.status = 'ACTIVE'
                              AND (o.type = 'NIGHT_DIGEST' OR (
                """ + ELIGIBLE_ACTIVITY + ")))))")
                .param("id", id).param("now", now.atOffset(ZoneOffset.UTC))
                .param("threshold", Visibility.REPORT_HIDE_THRESHOLD)
                .query(Boolean.class).single();
    }

    public Optional<PushContent> digestContent(Long parentId, Long memberId, Instant now, Instant cutoff) {
        return jdbc.sql("""
                WITH eligible AS (
                    SELECT DISTINCT ON (o.type, CASE WHEN o.type = 'PIN_LIKED' THEN o.pin_id ELSE o.notification_id END)
                        o.type, o.pin_id, COALESCE(reaction.member_id, o.actor_id) AS actor_id, o.notification_id,
                        COALESCE(reaction.nickname, actor.nickname) AS nickname,
                        n.save_count, reaction.today_song_id, o.reaction_tier, reaction.actor_count, o.created_at, o.id
                    FROM notification_push_outbox o
                    LEFT JOIN member actor ON actor.id = o.actor_id
                    JOIN notification n ON n.id = o.notification_id AND n.recipient_id = o.recipient_id AND n.type = o.type
                """ + TODAY_SONG_CONTENT + """
                    WHERE o.digest_parent_id = :parent AND o.recipient_id = :member
                      AND o.status = 'PENDING' AND o.expires_at > :now
                      AND n.read_at IS NULL AND n.withdrawn_at IS NULL AND n.created_at > :cutoff
                      AND
                """ + ELIGIBLE_ACTIVITY + """
                    ORDER BY o.type, CASE WHEN o.type = 'PIN_LIKED' THEN o.pin_id ELSE o.notification_id END,
                             o.created_at DESC, o.id DESC
                )
                SELECT *, count(*) OVER () AS item_count FROM eligible ORDER BY created_at DESC, id DESC LIMIT 1
                """).param("parent", parentId).param("member", memberId)
                .param("now", now.atOffset(ZoneOffset.UTC)).param("cutoff", cutoff.atOffset(ZoneOffset.UTC))
                .param("threshold", Visibility.REPORT_HIDE_THRESHOLD)
                .query((rs, row) -> {
                    long count = rs.getLong("item_count");
                    return count > 1 ? new PushContent("NIGHT_DIGEST", null, null, null, null, count, null, null, null)
                            : new PushContent(rs.getString("type"), rs.getObject("pin_id", Long.class),
                                    rs.getObject("actor_id", Long.class), rs.getLong("notification_id"),
                                    rs.getString("nickname"),
                                    rs.getObject("reaction_tier") == null ? count : rs.getLong("actor_count"),
                                    rs.getObject("save_count", Integer.class),
                                    rs.getObject("today_song_id", Long.class), rs.getObject("reaction_tier", Integer.class));
                }).optional();
    }

    public void cancel(Long id, Instant now) {
        jdbc.sql("""
                UPDATE notification_push_outbox SET status =
                    CASE WHEN expires_at <= :now THEN 'EXPIRED' ELSE 'CANCELLED' END,
                    updated_at = clock_timestamp()
                WHERE id = :id AND status = 'PENDING'
                """).param("id", id).param("now", now.atOffset(ZoneOffset.UTC)).update();
        jdbc.sql("""
                UPDATE notification_push_delivery SET status = 'CANCELLED', updated_at = clock_timestamp()
                WHERE outbox_id = :id AND status IN ('PENDING','RETRY')
                """).param("id", id).update();
    }

    public void createDeliveries(Long id) {
        jdbc.sql("""
                INSERT INTO notification_push_delivery (outbox_id, session_id, registration_version, next_attempt_at)
                SELECT o.id, s.id, d.registration_version, clock_timestamp()
                FROM notification_push_outbox o
                JOIN device_token d ON d.member_id = o.recipient_id
                JOIN fcm_session s ON s.id = d.fcm_session_id AND s.member_id = d.member_id
                WHERE o.id = :id AND NOT o.deliveries_initialized
                  AND s.revoked_at IS NULL AND s.expires_at > clock_timestamp()
                ON CONFLICT ON CONSTRAINT uk_push_delivery_session DO NOTHING
                """).param("id", id).update();
        jdbc.sql("UPDATE notification_push_outbox SET deliveries_initialized = true WHERE id = :id")
                .param("id", id).update();
        jdbc.sql("""
                UPDATE notification_push_delivery SET status = 'RETRY', updated_at = clock_timestamp()
                WHERE outbox_id = :id AND status = 'SENDING'
                """).param("id", id).update();
    }

    public List<Long> dueDeliveries(Long id) {
        return jdbc.sql("""
                SELECT id FROM notification_push_delivery WHERE outbox_id = :id
                  AND status IN ('PENDING','RETRY') AND next_attempt_at <= clock_timestamp()
                ORDER BY id
                """).param("id", id).query(Long.class).list();
    }

    public Optional<Attempt> findAttempt(Long outboxId, Long deliveryId) {
        return jdbc.sql("""
                SELECT d.token, p.session_id, p.registration_version, p.attempts + 1 AS attempt,
                       o.type, o.pin_id, COALESCE(reaction.member_id, o.actor_id) AS actor_id,
                       o.notification_id, o.id AS outbox_id, COALESCE(reaction.nickname, actor.nickname) AS nickname,
                       milestone.step AS save_count, reaction.today_song_id, o.reaction_tier, reaction.actor_count
                FROM notification_push_delivery p
                JOIN notification_push_outbox o ON o.id = p.outbox_id
                LEFT JOIN member actor ON actor.id = o.actor_id
                """ + TODAY_SONG_CONTENT + """
                LEFT JOIN pin_save_milestone milestone ON milestone.event_id = o.event_id AND o.type = 'PIN_SAVE_MILESTONE'
                JOIN device_token d ON d.fcm_session_id = p.session_id
                  AND d.member_id = o.recipient_id AND d.registration_version = p.registration_version
                JOIN fcm_session s ON s.id = d.fcm_session_id AND s.member_id = d.member_id
                WHERE p.id = :delivery AND o.id = :outbox AND p.status IN ('PENDING','RETRY')
                  AND p.attempts < 3 AND p.next_attempt_at <= clock_timestamp()
                  AND s.revoked_at IS NULL AND s.expires_at > clock_timestamp()
                  AND (o.type <> 'TODAY_SONG_REACTION' OR reaction.today_song_id IS NOT NULL)
                """).param("delivery", deliveryId).param("outbox", outboxId)
                .param("threshold", Visibility.REPORT_HIDE_THRESHOLD)
                .query((rs, row) -> new Attempt(rs.getString("token"), rs.getObject("session_id", UUID.class),
                        rs.getObject("registration_version", UUID.class), rs.getInt("attempt"),
                        rs.getString("type"), rs.getObject("pin_id", Long.class), rs.getLong("actor_id"),
                        rs.getObject("notification_id", Long.class), rs.getLong("outbox_id"))
                        .withContent(new PushContent(rs.getString("type"), rs.getObject("pin_id", Long.class),
                                rs.getObject("actor_id", Long.class), rs.getObject("notification_id", Long.class),
                                rs.getString("nickname"), rs.getLong("actor_count"), rs.getObject("save_count", Integer.class),
                                rs.getObject("today_song_id", Long.class), rs.getObject("reaction_tier", Integer.class)), null)).optional();
    }

    public void markSending(Long deliveryId) {
        int changed = jdbc.sql("""
                UPDATE notification_push_delivery SET status = 'SENDING', attempts = attempts + 1,
                    updated_at = clock_timestamp() WHERE id = :id AND status IN ('PENDING','RETRY')
                """).param("id", deliveryId).update();
        if (changed != 1) {
            throw new IllegalStateException("발송 준비 상태가 변경되었습니다.");
        }
    }

    public void rejectUnavailable(Long deliveryId) {
        jdbc.sql("""
                UPDATE notification_push_delivery SET status = CASE WHEN attempts >= 3 THEN 'FAILED' ELSE 'CANCELLED' END,
                    failure_reason = CASE WHEN attempts >= 3 THEN 'ATTEMPTS_EXHAUSTED' ELSE 'REGISTRATION_CHANGED' END,
                    updated_at = clock_timestamp() WHERE id = :id AND status IN ('PENDING','RETRY')
                """).param("id", deliveryId).update();
    }

    public Optional<Long> findRecipient(Long outboxId) {
        return jdbc.sql("SELECT recipient_id FROM notification_push_outbox WHERE id = :id")
                .param("id", outboxId).query(Long.class).optional();
    }

    public void suppressAdmission(Long id, UUID lease, String reason, Instant now) {
        int changed = jdbc.sql("""
                UPDATE notification_push_outbox SET status = 'CANCELLED', admission_block_reason = :reason, admission_blocked_at = :now,
                    lease_id = NULL, lease_until = NULL, updated_at = :now
                WHERE id = :id AND lease_id = :lease AND lease_until > clock_timestamp()
                    AND status = 'PENDING' AND admission_block_reason IS NULL
                """).param("id", id).param("lease", lease).param("reason", reason)
                .param("now", now.atOffset(ZoneOffset.UTC)).update();
        if (changed == 1) {
            jdbc.sql("""
                    UPDATE notification_push_delivery SET status = 'CANCELLED', failure_reason = :reason,
                        updated_at = :now WHERE outbox_id = :id AND status IN ('PENDING','RETRY')
                    """).param("id", id).param("reason", reason).param("now", now.atOffset(ZoneOffset.UTC)).update();
        }
    }

    public void record(Long deliveryId, String status, String reason, int delaySeconds, Instant retryAfter) {
        // PostgreSQL의 마이크로초 정밀도로 내림되어 Retry-After 전에 재시도하는 것을 방지한다.
        Instant roundedRetryAfter = retryAfter;
        if (retryAfter != null && retryAfter.getNano() % 1000 != 0) {
            roundedRetryAfter = retryAfter.truncatedTo(java.time.temporal.ChronoUnit.MICROS).plusNanos(1000);
        }
        jdbc.sql("""
                UPDATE notification_push_delivery SET status = CASE WHEN :status = 'RETRY' AND NOT EXISTS (SELECT 1 FROM notification_push_outbox o WHERE o.id = notification_push_delivery.outbox_id AND o.status = 'PENDING' AND o.expires_at > clock_timestamp()) THEN 'CANCELLED' ELSE :status END, failure_reason = :reason,
                    next_attempt_at = GREATEST(clock_timestamp() + :delay * interval '1 second', :retryAfter),
                    updated_at = clock_timestamp()
                WHERE id = :id AND status = 'SENDING'
                """).param("id", deliveryId).param("status", status).param("reason", reason)
                .param("delay", delaySeconds).param("retryAfter", roundedRetryAfter == null ? null : roundedRetryAfter.atOffset(ZoneOffset.UTC),
                        java.sql.Types.TIMESTAMP_WITH_TIMEZONE).update();
    }

    public void finish(Long id, UUID lease) {
        jdbc.sql("""
                UPDATE notification_push_outbox o SET
                    status = CASE WHEN EXISTS (SELECT 1 FROM notification_push_delivery d
                        WHERE d.outbox_id = o.id AND d.status IN ('PENDING','RETRY','SENDING'))
                        THEN 'PENDING' ELSE 'COMPLETED' END,
                    available_at = LEAST(o.expires_at,
                        COALESCE((SELECT min(d.next_attempt_at) FROM notification_push_delivery d
                        WHERE d.outbox_id = o.id AND d.status IN ('PENDING','RETRY')), o.available_at)),
                    lease_id = NULL, lease_until = NULL, updated_at = clock_timestamp()
                WHERE o.id = :id AND lease_id = :lease AND status = 'PENDING'
                """).param("id", id).param("lease", lease).update();
    }

    public record PushContent(String type, Long pinId, Long actorId, Long notificationId,
                              String nickname, long count, Integer saveCount, Long todaySongId, Integer reactionTier) {}

    // 토큰이 자동 생성된 toString()에 포함되지 않도록 일반 클래스를 사용한다.
    @lombok.Getter
    @lombok.RequiredArgsConstructor
    public static class Attempt {
        private final String token;
        private final UUID sessionId;
        private final UUID registrationVersion;
        private final int attempt;
        private final String type;
        private final Long pinId;
        private final Long actorId;
        private final Long notificationId;
        private final Long outboxId;
        private PushContent content;
        private Instant preparedAt;

        public Attempt withContent(PushContent content, Instant preparedAt) {
            this.content = content;
            this.preparedAt = preparedAt;
            return this;
        }
    }
}
