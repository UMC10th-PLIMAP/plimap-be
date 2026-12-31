package com.example.plimap.domain.notification.repository;

import com.example.plimap.global.visibility.Visibility;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TodaySongReactionNoticeRepository {
    private final JdbcClient jdbc;

    public void initialize(Long songId) {
        jdbc.sql("""
                INSERT INTO today_song_reaction_notice (today_song_id) VALUES (:song)
                ON CONFLICT (today_song_id) DO NOTHING
                """).param("song", songId).update();
    }

    public Optional<Notice> lock(Long songId) {
        return jdbc.sql("""
                SELECT last_notified_tier, dispatch_at
                FROM today_song_reaction_notice WHERE today_song_id = :song FOR UPDATE
                """).param("song", songId)
                .query((rs, row) -> new Notice(rs.getInt("last_notified_tier"), rs.getTimestamp("dispatch_at") != null))
                .optional();
    }

    public Summary summarize(Long songId, Long ownerId) {
        return jdbc.sql("""
                SELECT r.member_id, r.reaction_emoji_id, count(*) OVER () AS actor_count
                FROM today_song_reaction r JOIN member m ON m.id = r.member_id
                WHERE r.today_song_id = :song AND m.status = 'ACTIVE' AND m.deleted_at IS NULL
                  AND m.report_count < :threshold
                  AND NOT EXISTS (SELECT 1 FROM member_block b WHERE (b.blocker_id, b.blocked_id)
                      IN ((:owner, r.member_id), (r.member_id, :owner)))
                ORDER BY r.created_at DESC, r.member_id DESC LIMIT 1
                """).param("song", songId).param("owner", ownerId).param("threshold", Visibility.REPORT_HIDE_THRESHOLD)
                .query((rs, row) -> new Summary(rs.getLong("member_id"), rs.getString("reaction_emoji_id"),
                        rs.getInt("actor_count"))).optional().orElse(new Summary(null, null, 0));
    }

    public boolean hasPreviousReactor(Long songId, Long actorId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM today_song_reaction WHERE today_song_id = :song AND member_id <> :actor)
                """).param("song", songId).param("actor", actorId).query(Boolean.class).single();
    }

    public Long upsertNotification(Long songId, Long ownerId, Summary summary, boolean newReactor) {
        return jdbc.sql("""
                INSERT INTO notification (recipient_id, actor_id, type, actor_count, today_song_id, reaction_emoji_id)
                VALUES (:owner, :actor, 'TODAY_SONG_REACTION', :count, :song, :emoji)
                ON CONFLICT (today_song_id) WHERE today_song_id IS NOT NULL DO UPDATE SET
                    actor_id = EXCLUDED.actor_id, actor_count = EXCLUDED.actor_count,
                    reaction_emoji_id = EXCLUDED.reaction_emoji_id, updated_at = clock_timestamp(),
                    created_at = CASE WHEN :newReactor THEN clock_timestamp() ELSE notification.created_at END,
                    read_at = CASE WHEN :newReactor THEN NULL ELSE notification.read_at END,
                    withdrawn_at = NULL, withdrawal_reason = NULL
                RETURNING id
                """).param("song", songId).param("owner", ownerId).param("actor", summary.actorId())
                .param("count", summary.count()).param("emoji", summary.emoji())
                .param("newReactor", newReactor).query(Long.class).single();
    }

    public void refreshNotification(Long songId, Summary summary) {
        jdbc.sql("""
                UPDATE notification SET actor_id = :actor, actor_count = :count, reaction_emoji_id = :emoji,
                    withdrawn_at = CASE WHEN :count = 0 THEN clock_timestamp() END,
                    withdrawal_reason = CASE WHEN :count = 0 THEN 'BLOCKED' END,
                    updated_at = clock_timestamp()
                WHERE today_song_id = :song
                """).param("song", songId).param("actor", summary.actorId()).param("count", summary.count())
                .param("emoji", summary.emoji()).update();
    }

    public List<Target> findBetween(Long first, Long second) {
        return jdbc.sql("""
                SELECT n.today_song_id, n.recipient_id FROM notification n
                WHERE n.type = 'TODAY_SONG_REACTION' AND n.recipient_id IN (:first, :second)
                  AND EXISTS (SELECT 1 FROM today_song_reaction r WHERE r.today_song_id = n.today_song_id
                      AND (n.recipient_id, r.member_id) IN ((:first, :second), (:second, :first)))
                """).param("first", first).param("second", second)
                .query((rs, row) -> new Target(rs.getLong("today_song_id"), rs.getLong("recipient_id"))).list();
    }

    public void startWindow(Long songId, Instant dispatchAt) {
        jdbc.sql("""
                UPDATE today_song_reaction_notice SET dispatch_at = :at
                WHERE today_song_id = :song AND dispatch_at IS NULL
                """).param("song", songId).param("at", dispatchAt.atOffset(ZoneOffset.UTC)).update();
    }

    public void complete(Long songId, int tier) {
        jdbc.sql("""
                UPDATE today_song_reaction_notice SET last_notified_tier = :tier, dispatch_at = NULL
                WHERE today_song_id = :song
                """).param("song", songId).param("tier", tier).update();
    }

    public List<Target> findDue(Instant now) {
        return jdbc.sql("""
                SELECT n.today_song_id, s.member_id FROM today_song_reaction_notice n
                JOIN today_song s ON s.id = n.today_song_id
                WHERE n.dispatch_at <= :now ORDER BY n.dispatch_at, n.today_song_id LIMIT 100
                """).param("now", now.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new Target(rs.getLong("today_song_id"), rs.getLong("member_id"))).list();
    }

    public Optional<Pending> lockDue(Long songId, Instant now) {
        return jdbc.sql("""
                SELECT n.last_notified_tier, a.id FROM today_song_reaction_notice n
                JOIN today_song s ON s.id = n.today_song_id
                LEFT JOIN notification a ON a.today_song_id = n.today_song_id
                WHERE n.today_song_id = :song AND n.dispatch_at <= :now AND s.deleted_at IS NULL
                FOR UPDATE OF n SKIP LOCKED
                """).param("song", songId).param("now", now.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new Pending(rs.getInt("last_notified_tier"), rs.getObject("id", Long.class))).optional();
    }

    public void remove(Long songId) {
        jdbc.sql("""
                UPDATE notification_push_outbox SET status = 'CANCELLED', updated_at = clock_timestamp()
                WHERE status = 'PENDING' AND notification_id = (SELECT id FROM notification WHERE today_song_id = :song)
                """).param("song", songId).update();
        jdbc.sql("DELETE FROM notification WHERE today_song_id = :song").param("song", songId).update();
        jdbc.sql("DELETE FROM today_song_reaction_notice WHERE today_song_id = :song").param("song", songId).update();
    }

    public record Notice(int lastTier, boolean pending) {}
    public record Summary(Long actorId, String emoji, int count) {}
    public record Target(Long songId, Long ownerId) {}
    public record Pending(int lastTier, Long notificationId) {}
}
