package com.example.plimap.domain.notification.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import com.example.plimap.global.visibility.Visibility;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationLifecycleRepository {

    private final JdbcClient jdbc;

    public boolean hasFirstSaveToWithdraw(Long placeId, Long actorId) {
        return jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM place p WHERE p.id = :place
                      AND (EXISTS (
                          SELECT 1 FROM notification n WHERE n.pin_id = p.first_pin_id AND n.actor_id = :actor
                            AND n.type = 'PIN_SAVED' AND n.read_at IS NULL AND n.withdrawn_at IS NULL
                      ) OR EXISTS (
                          SELECT 1 FROM notification_push_outbox o
                          WHERE o.pin_id = p.first_pin_id AND o.actor_id = :actor
                            AND o.type = 'PIN_SAVED' AND o.status = 'PENDING'
                      ))
                )
                """).param("place", placeId).param("actor", actorId).query(Boolean.class).single();
    }

    public void withdrawFirstSave(Long recipient, Long actor, Long pin) {
        jdbc.sql("""
                UPDATE notification SET withdrawn_at = clock_timestamp(), withdrawal_reason = 'SAVE_CANCELLED',
                    updated_at = clock_timestamp()
                WHERE recipient_id = :recipient AND actor_id = :actor AND pin_id = :pin
                  AND type = 'PIN_SAVED' AND read_at IS NULL AND withdrawn_at IS NULL
                """).param("recipient", recipient).param("actor", actor).param("pin", pin).update();
    }

    public boolean isBlocked(Long recipientId, Long actorId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM member_block
                WHERE (blocker_id, blocked_id) IN ((:recipient, :actor), (:actor, :recipient)))
                """).param("recipient", recipientId).param("actor", actorId).query(Boolean.class).single();
    }

    public boolean lockVisiblePin(Long pinId) {
        return jdbc.sql("""
                SELECT id FROM pin WHERE id = :pin AND deleted_at IS NULL AND report_count < :threshold
                FOR NO KEY UPDATE
                """).param("pin", pinId)
                .param("threshold", Visibility.REPORT_HIDE_THRESHOLD)
                .query(Long.class).optional().isPresent();
    }

    public Optional<Instant> consumeLike(Long pinId, Long actorId, UUID eventId) {
        return jdbc.sql("""
                UPDATE pin_like SET notification_event_id = NULL
                WHERE pin_id = :pin AND member_id = :actor AND notification_event_id = :event
                RETURNING created_at
                """).param("pin", pinId).param("actor", actorId).param("event", eventId)
                .query(OffsetDateTime.class).optional().map(OffsetDateTime::toInstant);
    }

    public Optional<Instant> consumeFollow(Long recipientId, Long actorId, UUID eventId) {
        return jdbc.sql("""
                UPDATE member_follow SET notification_event_id = NULL
                WHERE following_id = :recipient AND follower_id = :actor AND notification_event_id = :event
                RETURNING notification_event_at
                """).param("recipient", recipientId).param("actor", actorId).param("event", eventId)
                .query(OffsetDateTime.class).optional().map(OffsetDateTime::toInstant);
    }

    public void invalidatePinEvents(Long pinId) {
        jdbc.sql("UPDATE pin_like SET notification_event_id = NULL WHERE pin_id = :pin AND notification_event_id IS NOT NULL")
                .param("pin", pinId).update();
    }

    public Long addLike(Long recipientId, Long actorId, Long pinId, LocalDate day, Instant occurredAt) {
        Long groupId = jdbc.sql("""
                INSERT INTO notification (recipient_id, actor_id, pin_id, type, group_date)
                VALUES (:recipient, :actor, :pin, 'PIN_LIKED', :day)
                ON CONFLICT (recipient_id, pin_id, group_date) WHERE group_date IS NOT NULL
                DO UPDATE SET updated_at = clock_timestamp()
                RETURNING id
                """).param("recipient", recipientId).param("actor", actorId).param("pin", pinId)
                .param("day", day).query(Long.class).single();

        jdbc.sql("""
                INSERT INTO notification_like_contribution (notification_id, actor_id, occurred_at)
                VALUES (:id, :actor, :occurred)
                ON CONFLICT (notification_id, actor_id) DO NOTHING
                """).param("id", groupId).param("actor", actorId)
                .param("occurred", occurredAt.atOffset(ZoneOffset.UTC)).update();
        refreshGroups(List.of(groupId), false);
        return groupId;
    }

    public void cancelLike(Long recipientId, Long actorId, Long pinId) {
        List<Long> groups = jdbc.sql("""
                SELECT n.id FROM notification n
                JOIN notification_like_contribution c ON c.notification_id = n.id
                WHERE n.recipient_id = :recipient AND n.pin_id = :pin AND c.actor_id = :actor
                ORDER BY n.id FOR UPDATE OF n
                """).param("recipient", recipientId).param("pin", pinId).param("actor", actorId)
                .query(Long.class).list();
        removeContributions(groups, List.of(actorId));
        refreshGroups(groups, false);

        jdbc.sql("""
                UPDATE notification SET withdrawn_at = clock_timestamp(), withdrawal_reason = 'LIKE_CANCELLED',
                    updated_at = clock_timestamp()
                WHERE recipient_id = :recipient AND actor_id = :actor AND pin_id = :pin
                  AND type = 'PIN_LIKED' AND group_date IS NULL AND read_at IS NULL AND withdrawn_at IS NULL
                """).param("recipient", recipientId).param("actor", actorId).param("pin", pinId).update();
    }

    public void unfollow(Long recipientId, Long actorId) {
        jdbc.sql("""
                INSERT INTO notification_follow_history (recipient_id, actor_id, unfollowed_at, notification_id)
                VALUES (:recipient, :actor, clock_timestamp(), (
                    SELECT id FROM notification
                    WHERE recipient_id = :recipient AND actor_id = :actor AND type = 'FOLLOW'
                      AND withdrawn_at IS NULL
                    ORDER BY created_at DESC, id DESC LIMIT 1
                ))
                ON CONFLICT (recipient_id, actor_id) DO UPDATE SET
                    unfollowed_at = EXCLUDED.unfollowed_at, notification_id = COALESCE(EXCLUDED.notification_id, notification_follow_history.notification_id)
                """).param("recipient", recipientId).param("actor", actorId).update();
        jdbc.sql("""
                UPDATE notification SET withdrawn_at = clock_timestamp(), withdrawal_reason = 'UNFOLLOW',
                    updated_at = clock_timestamp()
                WHERE recipient_id = :recipient AND actor_id = :actor AND type = 'FOLLOW'
                  AND withdrawn_at IS NULL AND read_at IS NULL
                """).param("recipient", recipientId).param("actor", actorId).update();
    }

    public Optional<FollowHistory> findFollowHistory(Long recipientId, Long actorId) {
        return jdbc.sql("""
                SELECT unfollowed_at, notification_id FROM notification_follow_history
                WHERE recipient_id = :recipient AND actor_id = :actor AND unfollowed_at IS NOT NULL
                """).param("recipient", recipientId).param("actor", actorId)
                .query((rs, row) -> new FollowHistory(rs.getObject("unfollowed_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("notification_id", Long.class))).optional();
    }

    public void deleteWithdrawnFollow(Long notificationId, Long recipientId, Long actorId) {
        jdbc.sql("""
                DELETE FROM notification
                WHERE id = :id AND recipient_id = :recipient AND actor_id = :actor AND type = 'FOLLOW'
                  AND read_at IS NULL AND withdrawn_at IS NOT NULL AND withdrawal_reason = 'UNFOLLOW'
                """).param("id", notificationId).param("recipient", recipientId).param("actor", actorId).update();
    }

    public void block(Long firstId, Long secondId) {
        List<Long> groups = jdbc.sql("""
                SELECT n.id FROM notification n
                WHERE n.group_date IS NOT NULL
                  AND EXISTS (SELECT 1 FROM notification_like_contribution c
                      WHERE c.notification_id = n.id
                        AND (n.recipient_id, c.actor_id) IN ((:first, :second), (:second, :first)))
                ORDER BY n.id FOR UPDATE OF n
                """).param("first", firstId).param("second", secondId).query(Long.class).list();
        removeContributions(groups, List.of(firstId, secondId));
        refreshGroups(groups, true);

        jdbc.sql("""
                UPDATE notification SET withdrawn_at = clock_timestamp(), withdrawal_reason = 'BLOCKED',
                    group_date = NULL, updated_at = clock_timestamp()
                WHERE (recipient_id, actor_id) IN ((:first, :second), (:second, :first))
                  AND type <> 'TODAY_SONG_REACTION'
                  AND (group_date IS NULL OR actor_count = 0)
                """).param("first", firstId).param("second", secondId).update();
        jdbc.sql("""
                INSERT INTO notification_follow_history (recipient_id, actor_id, blocked_at)
                VALUES (:first, :second, clock_timestamp()), (:second, :first, clock_timestamp())
                ON CONFLICT (recipient_id, actor_id) DO UPDATE SET
                    blocked_at = EXCLUDED.blocked_at, unfollowed_at = NULL, notification_id = NULL
                """).param("first", firstId).param("second", secondId).update();
    }

    public Set<Long> findSuppressedPinRecipients(List<Long> recipients, Long actorId, Instant createdAt) {
        if (recipients.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(jdbc.sql("""
                SELECT recipient_id FROM notification_follow_history
                WHERE recipient_id IN (:recipients) AND actor_id = :actor AND blocked_at >= :created
                UNION
                SELECT blocked_id FROM member_block WHERE blocker_id = :actor AND blocked_id IN (:recipients)
                UNION
                SELECT blocker_id FROM member_block WHERE blocked_id = :actor AND blocker_id IN (:recipients)
                """).param("recipients", recipients).param("actor", actorId)
                .param("created", createdAt.atOffset(ZoneOffset.UTC)).query(Long.class).list());
    }

    public void removeMemberContributions(Long memberId) {
        List<Long> groups = jdbc.sql("""
                SELECT n.id FROM notification n
                JOIN notification_like_contribution c ON c.notification_id = n.id
                WHERE c.actor_id = :member ORDER BY n.id FOR UPDATE OF n
                """).param("member", memberId).query(Long.class).list();
        removeContributions(groups, List.of(memberId));
        refreshGroups(groups, true);
    }

    private void removeContributions(List<Long> groups, List<Long> actors) {
        if (groups.isEmpty()) {
            return;
        }
        jdbc.sql("""
                DELETE FROM notification_like_contribution
                WHERE notification_id IN (:groups) AND actor_id IN (:actors)
                """).param("groups", groups).param("actors", actors).update();
    }

    private void refreshGroups(List<Long> groups, boolean hideEmpty) {
        if (groups.isEmpty()) {
            return;
        }
        jdbc.sql("""
                WITH counts AS (
                    SELECT n.id, count(c.actor_id)::integer AS actor_count,
                           (array_agg(c.actor_id ORDER BY c.occurred_at DESC, c.actor_id DESC))[1] AS latest
                    FROM notification n LEFT JOIN notification_like_contribution c ON c.notification_id = n.id
                    WHERE n.id IN (:groups) GROUP BY n.id
                )
                UPDATE notification n SET actor_count = counts.actor_count,
                    actor_id = COALESCE(counts.latest, n.actor_id),
                    withdrawn_at = CASE
                        WHEN counts.actor_count = 0 AND (:hide OR n.read_at IS NULL) THEN clock_timestamp()
                        ELSE NULL END,
                    withdrawal_reason = CASE
                        WHEN counts.actor_count > 0 THEN NULL
                        WHEN :hide THEN 'BLOCKED'
                        WHEN n.read_at IS NULL THEN 'LIKE_CANCELLED'
                        ELSE NULL END,
                    group_date = CASE WHEN :hide AND counts.actor_count = 0 THEN NULL ELSE n.group_date END,
                    updated_at = clock_timestamp()
                FROM counts WHERE counts.id = n.id
                """).param("groups", groups).param("hide", hideEmpty).update();
    }

    public record FollowHistory(Instant unfollowedAt, Long notificationId) {}
}
