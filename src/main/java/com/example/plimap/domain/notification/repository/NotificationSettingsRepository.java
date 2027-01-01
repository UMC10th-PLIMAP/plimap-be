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
                    return new Settings(rs.getBoolean("like_and_save_enabled"), rs.getBoolean("follow_enabled"),
                            instant(rs.getObject("like_and_save_enabled_since", OffsetDateTime.class)),
                            instant(rs.getObject("follow_enabled_since", OffsetDateTime.class)),
                            rs.getBoolean("today_song_reaction_enabled"),
                            instant(rs.getObject("today_song_reaction_enabled_since", OffsetDateTime.class)));
                }).optional().orElse(new Settings(true, true, null, null));
    }

    public void save(Long memberId, Settings settings) {
        jdbc.sql("""
                INSERT INTO notification_settings (member_id, like_and_save_enabled, follow_enabled,
                    like_and_save_enabled_since, follow_enabled_since,
                    today_song_reaction_enabled, today_song_reaction_enabled_since)
                VALUES (:member, :likes, :follow, :likesSince, :followSince, :todaySong, :todaySongSince)
                ON CONFLICT (member_id) DO UPDATE SET like_and_save_enabled = EXCLUDED.like_and_save_enabled,
                    follow_enabled = EXCLUDED.follow_enabled, like_and_save_enabled_since = EXCLUDED.like_and_save_enabled_since,
                    follow_enabled_since = EXCLUDED.follow_enabled_since,
                    today_song_reaction_enabled = EXCLUDED.today_song_reaction_enabled,
                    today_song_reaction_enabled_since = EXCLUDED.today_song_reaction_enabled_since,
                    updated_at = clock_timestamp()
                """).param("member", memberId).param("likes", settings.likeAndSaveEnabled()).param("follow", settings.followEnabled())
                .param("likesSince", offset(settings.likeAndSaveEnabledSince()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("followSince", offset(settings.followEnabledSince()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("todaySong", settings.todaySongReactionEnabled())
                .param("todaySongSince", offset(settings.todaySongReactionEnabledSince()), Types.TIMESTAMP_WITH_TIMEZONE).update();
    }

    public boolean allows(Long memberId, NotificationChannelPolicy type, Instant occurredAt) {
        if (!type.joinsNightDigest()) {
            return true;
        }
        Settings settings = find(memberId);
        boolean enabled = switch (type) {
            case FOLLOW -> settings.followEnabled();
            case TODAY_SONG_REACTION -> settings.todaySongReactionEnabled();
            default -> settings.likeAndSaveEnabled();
        };
        Instant since = switch (type) {
            case FOLLOW -> settings.followEnabledSince();
            case TODAY_SONG_REACTION -> settings.todaySongReactionEnabledSince();
            default -> settings.likeAndSaveEnabledSince();
        };
        return enabled && (since == null || !occurredAt.isBefore(since));
    }

    private OffsetDateTime offset(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    public record Settings(boolean likeAndSaveEnabled, boolean followEnabled,
                           Instant likeAndSaveEnabledSince, Instant followEnabledSince,
                           boolean todaySongReactionEnabled, Instant todaySongReactionEnabledSince) {
        public Settings(boolean likeAndSaveEnabled, boolean followEnabled,
                Instant likeAndSaveEnabledSince, Instant followEnabledSince) {
            this(likeAndSaveEnabled, followEnabled, likeAndSaveEnabledSince, followEnabledSince, true, null);
        }
    }
}
