package com.example.plimap.domain.notification.repository;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationRetentionRepository {
    private final JdbcClient jdbc;

    public List<ExpiredNotification> findExpiredBatch(Instant cutoff) {
        return jdbc.sql("""
                SELECT id, recipient_id, actor_id FROM notification WHERE created_at <= :cutoff
                ORDER BY created_at, id LIMIT 100
                """).param("cutoff", cutoff.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new ExpiredNotification(rs.getLong("id"), rs.getLong("recipient_id"),
                        rs.getObject("actor_id", Long.class)))
                .list();
    }

    public int deleteExpiredBatch(Instant cutoff, List<Long> ids) {
        if (ids.isEmpty()) {
            return 0;
        }
        return jdbc.sql("""
                WITH expired AS (
                    SELECT id FROM notification WHERE id IN (:ids) AND created_at <= :cutoff
                    ORDER BY created_at, id FOR UPDATE SKIP LOCKED LIMIT 100
                )
                DELETE FROM notification n USING expired e WHERE n.id = e.id
                """).param("cutoff", cutoff.atOffset(ZoneOffset.UTC)).param("ids", ids).update();
    }

    public record ExpiredNotification(Long id, Long recipientId, Long actorId) {}
}
