package com.example.plimap.domain.notification.repository;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class SuspensionNotificationRepository {
    private final JdbcClient jdbc;

    public boolean start(Long memberId, UUID episodeId, boolean notifyLift) {
        return jdbc.sql("""
                INSERT INTO notification_suspension_episode (member_id, episode_id, notify_lift)
                VALUES (:member, :episode, :notifyLift)
                ON CONFLICT DO NOTHING
                """).param("member", memberId).param("episode", episodeId)
                .param("notifyLift", notifyLift).update() == 1;
    }

    public void finishBeforeReplacement(Long memberId, UUID replacementId) {
        jdbc.sql("""
                UPDATE notification_suspension_episode SET lifted_at = clock_timestamp()
                WHERE member_id = :member AND lifted_at IS NULL
                  AND NOT EXISTS (SELECT 1 FROM notification_suspension_episode WHERE episode_id = :replacement)
                """).param("member", memberId).param("replacement", replacementId).update();
    }

    public boolean finish(Long memberId) {
        return jdbc.sql("""
                UPDATE notification_suspension_episode SET lifted_at = clock_timestamp()
                WHERE member_id = :member AND lifted_at IS NULL
                RETURNING notify_lift
                """).param("member", memberId).query(Boolean.class).optional().orElse(false);
    }
}
