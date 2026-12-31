package com.example.plimap.domain.notification.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationPushNightRepository {
    private final JdbcClient jdbc;

    public Optional<Long> findByKey(String key) {
        return jdbc.sql("SELECT id FROM notification_push_outbox WHERE deduplication_key = :key")
                .param("key", key).query(Long.class).optional();
    }

    public Optional<Work> findPending(Long id, Instant now) {
        return jdbc.sql("""
                SELECT o.type, EXISTS (SELECT 1 FROM notification_push_delivery d
                    WHERE d.outbox_id = o.id AND d.attempts > 0) AS attempted
                FROM notification_push_outbox o
                WHERE o.id = :id AND o.status = 'PENDING' AND o.digest_parent_id IS NULL
                  AND o.expires_at > :now
                """).param("id", id).param("now", offset(now))
                .query((rs, row) -> new Work(rs.getString("type"), rs.getBoolean("attempted"))).optional();
    }

    public boolean attach(Long source, Long member, Instant now, Instant release, Instant deadline) {
        String key = "NIGHT_DIGEST:" + member + ":" + release;
        jdbc.sql("""
                INSERT INTO notification_push_outbox
                    (recipient_id, type, event_id, deduplication_key, available_at, expires_at, status, created_at, updated_at)
                SELECT :member, 'NIGHT_DIGEST', gen_random_uuid(), :key, :release, :deadline, 'PENDING', :now, :now
                WHERE clock_timestamp() < :deadline
                ON CONFLICT (deduplication_key) DO NOTHING
                """).param("member", member).param("key", key).param("release", offset(release))
                .param("deadline", offset(deadline)).param("now", offset(now)).update();
        var parent = jdbc.sql("""
                SELECT id FROM notification_push_outbox
                WHERE deduplication_key = :key AND recipient_id = :member AND type = 'NIGHT_DIGEST'
                  AND status = 'PENDING' AND NOT deliveries_initialized
                FOR UPDATE
                """).param("key", key).param("member", member).query(Long.class).optional();
        if (parent.isEmpty()) {
            return false;
        }
        int changed = jdbc.sql("""
                UPDATE notification_push_outbox
                SET digest_parent_id = :parent, available_at = :release, expires_at = :deadline,
                    lease_id = NULL, lease_until = NULL, updated_at = :now
                WHERE id = :source AND recipient_id = :member AND status = 'PENDING'
                    AND digest_parent_id IS NULL
                    AND type IN ('FOLLOW','PIN_LIKED','PIN_SAVED','PIN_SAVE_MILESTONE','TODAY_SONG_REACTION')
                    AND clock_timestamp() < :deadline
                """).param("parent", parent.get()).param("source", source).param("member", member)
                .param("release", offset(release)).param("deadline", offset(deadline)).param("now", offset(now)).update();
        if (changed == 1) {
            jdbc.sql("""
                    UPDATE notification_push_delivery SET status = 'CANCELLED', updated_at = :now
                    WHERE outbox_id = :source AND status IN ('PENDING','RETRY') AND attempts = 0
                    """).param("source", source).param("now", offset(now)).update();
        }
        return changed == 1;
    }

    public void defer(Long id, Instant now, Instant release, Instant deadline) {
        jdbc.sql("""
                UPDATE notification_push_outbox
                SET available_at = LEAST(:release, COALESCE(:deadline, expires_at)),
                    expires_at = COALESCE(:deadline, expires_at),
                    lease_id = NULL, lease_until = NULL, updated_at = :now
                WHERE id = :id AND status = 'PENDING'
                """).param("id", id).param("release", offset(release))
                .param("deadline", deadline == null ? null : offset(deadline), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .param("now", offset(now)).update();
    }

    public void finishSourcesBatch() {
        jdbc.sql("""
                WITH finished AS (
                    SELECT c.id, p.status FROM notification_push_outbox c
                    JOIN notification_push_outbox p ON p.id = c.digest_parent_id
                    WHERE c.status = 'PENDING' AND p.status IN ('CANCELLED','COMPLETED','EXPIRED')
                    ORDER BY c.id LIMIT 100 FOR UPDATE OF c SKIP LOCKED
                )
                UPDATE notification_push_outbox c SET status = f.status, updated_at = clock_timestamp()
                FROM finished f WHERE c.id = f.id
                """).update();
    }

    private static final String OLD_DIGEST = """
            type = 'NIGHT_DIGEST' AND status IN ('CANCELLED','COMPLETED','EXPIRED')
              AND expires_at < :cutoff AND (lease_until IS NULL OR lease_until <= :now)
            """;

    public List<DigestKey> findOldDigests(Instant cutoff, Instant now) {
        return jdbc.sql("SELECT id, recipient_id FROM notification_push_outbox WHERE " + OLD_DIGEST
                        + " ORDER BY expires_at, id LIMIT 100")
                .param("cutoff", offset(cutoff)).param("now", offset(now))
                .query((rs, row) -> new DigestKey(rs.getLong("id"), rs.getLong("recipient_id"))).list();
    }

    public void deleteOldDigest(DigestKey key, Instant cutoff, Instant now) {
        jdbc.sql("DELETE FROM notification_push_outbox WHERE id = :id AND " + OLD_DIGEST)
                .param("id", key.id()).param("cutoff", offset(cutoff)).param("now", offset(now)).update();
    }

    public record DigestKey(Long id, Long memberId) {}

    private static OffsetDateTime offset(Instant now) {
        return now.atOffset(ZoneOffset.UTC);
    }

    public record Work(String type, boolean attempted) {}
}
