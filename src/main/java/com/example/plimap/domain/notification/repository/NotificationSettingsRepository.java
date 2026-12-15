package com.example.plimap.domain.notification.repository;

import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.sql.Types;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationSettingsRepository {
    private final JdbcClient jdbc;

    public Instant currentTime() {
        return jdbc.sql("SELECT clock_timestamp()")
                .query(OffsetDateTime.class).single().toInstant();
    }

    public Settings find(Long memberId) {
        return jdbc.sql("SELECT * FROM notification_settings WHERE member_id = :member")
                .param("member", memberId).query((rs, row) -> {
                    OffsetDateTime likesSince = rs.getObject("like_and_save_enabled_since", OffsetDateTime.class);
                    OffsetDateTime followSince = rs.getObject("follow_enabled_since", OffsetDateTime.class);
                    return new Settings(rs.getBoolean("like_and_save_enabled"), rs.getBoolean("follow_enabled"),
                            likesSince == null ? null : likesSince.toInstant(), followSince == null ? null : followSince.toInstant());
                }).optional().orElse(new Settings(true, true, null, null));
    }

    public void save(Long memberId, Settings settings) {
        jdbc.sql("""
                INSERT INTO notification_settings (member_id, like_and_save_enabled, follow_enabled,
                    like_and_save_enabled_since, follow_enabled_since)
                VALUES (:member, :likes, :follow, :likesSince, :followSince)
                ON CONFLICT (member_id) DO UPDATE SET like_and_save_enabled = EXCLUDED.like_and_save_enabled,
                    follow_enabled = EXCLUDED.follow_enabled, like_and_save_enabled_since = EXCLUDED.like_and_save_enabled_since,
                    follow_enabled_since = EXCLUDED.follow_enabled_since, updated_at = clock_timestamp()
                """).param("member", memberId).param("likes", settings.likeAndSaveEnabled()).param("follow", settings.followEnabled())
                .param("likesSince", offset(settings.likeAndSaveEnabledSince()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("followSince", offset(settings.followEnabledSince()), Types.TIMESTAMP_WITH_TIMEZONE).update();
    }

    public boolean allows(Long memberId, NotificationChannelPolicy type, Instant occurredAt) {
        if (type != NotificationChannelPolicy.PIN_LIKED && type != NotificationChannelPolicy.PIN_SAVED && type != NotificationChannelPolicy.FOLLOW) {
            return true;
        }
        Settings settings = find(memberId);
        boolean follow = type == NotificationChannelPolicy.FOLLOW;
        boolean enabled = follow ? settings.followEnabled() : settings.likeAndSaveEnabled();
        Instant since = follow ? settings.followEnabledSince() : settings.likeAndSaveEnabledSince();
        return enabled && (since == null || !occurredAt.isBefore(since));
    }

    public void cancelDisabled(Long memberId, Settings settings) {
        jdbc.sql("""
                UPDATE notification_push_outbox SET status = 'CANCELLED', updated_at = clock_timestamp()
                WHERE recipient_id = :member AND status = 'PENDING'
                  AND ((type IN ('PIN_LIKED', 'PIN_SAVED') AND NOT :likes) OR (type = 'FOLLOW' AND NOT :follow))
                """).param("member", memberId).param("likes", settings.likeAndSaveEnabled()).param("follow", settings.followEnabled()).update();
        jdbc.sql("""
                UPDATE notification_push_delivery d SET status = 'CANCELLED', updated_at = clock_timestamp()
                FROM notification_push_outbox o WHERE o.id = d.outbox_id AND o.recipient_id = :member
                  AND o.status = 'CANCELLED' AND d.status IN ('PENDING','RETRY')
                  AND ((o.type IN ('PIN_LIKED', 'PIN_SAVED') AND NOT :likes) OR (o.type = 'FOLLOW' AND NOT :follow))
                """).param("member", memberId).param("likes", settings.likeAndSaveEnabled()).param("follow", settings.followEnabled()).update();
    }

    private OffsetDateTime offset(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    public record Settings(boolean likeAndSaveEnabled, boolean followEnabled,
                           Instant likeAndSaveEnabledSince, Instant followEnabledSince) {}
}
