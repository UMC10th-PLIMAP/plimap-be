package com.example.plimap.domain.notification.repository;

import com.example.plimap.domain.notification.entity.NotificationPushOutbox;
import java.time.Instant;
import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface NotificationPushOutboxRepository extends Repository<NotificationPushOutbox, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO notification_push_outbox
                (recipient_id, actor_id, pin_id, type, event_id, deduplication_key,
                 available_at, expires_at, status, created_at, updated_at)
            VALUES
                (:recipientId, :actorId, :pinId, :type, :eventId, :key,
                 :availableAt, :expiresAt, 'PENDING', :now, :now)
            ON CONFLICT ON CONSTRAINT uk_notification_push_outbox_dedup DO NOTHING
            """, nativeQuery = true)
    int insertCandidate(Long recipientId, Long actorId, Long pinId, String type, UUID eventId,
                        String key, Instant availableAt, Instant expiresAt, Instant now);

    @Modifying
    @Query(value = """
            INSERT INTO notification_push_outbox
                (recipient_id, actor_id, notification_id, type, reaction_tier, event_id, deduplication_key,
                 available_at, expires_at, status, created_at, updated_at)
            VALUES (:recipientId, :actorId, :notificationId, 'TODAY_SONG_REACTION', :tier, :eventId,
                    :key, :availableAt, :expiresAt, 'PENDING', :now, :now)
            ON CONFLICT ON CONSTRAINT uk_notification_push_outbox_dedup DO NOTHING
            """, nativeQuery = true)
    int insertTodaySongCandidate(Long recipientId, Long actorId, Long notificationId, int tier, UUID eventId,
                                 String key, Instant availableAt, Instant expiresAt, Instant now);

    @Modifying
    @Query(value = """
            UPDATE notification_push_outbox
               SET notification_id = :notificationId
             WHERE deduplication_key = :key
            """, nativeQuery = true)
    void attachNotification(String key, Long notificationId);

    @Modifying
    @Query(value = "UPDATE notification_push_outbox SET status = :status, updated_at = :now WHERE id = :id AND status = 'PENDING'",
            nativeQuery = true)
    void terminateCandidate(Long id, String status, Instant now);

    @Modifying
    @Query(value = """
            UPDATE notification_push_outbox SET status = 'CANCELLED', updated_at = clock_timestamp()
            WHERE status = 'PENDING' AND recipient_id = :recipient AND actor_id = :actor
              AND type = :type AND (CAST(:pinId AS bigint) IS NULL OR pin_id = :pinId)
            """, nativeQuery = true)
    void cancelActivity(Long recipient, Long actor, String type, Long pinId);

    @Modifying
    @Query(value = """
            UPDATE notification_push_outbox SET status = 'CANCELLED', updated_at = clock_timestamp()
            WHERE status = 'PENDING'
              AND (recipient_id, actor_id) IN ((:first, :second), (:second, :first))
            """, nativeQuery = true)
    void cancelBetween(Long first, Long second);

    @Modifying
    @Query(value = """
            UPDATE notification_push_outbox SET status = 'CANCELLED', updated_at = clock_timestamp()
            WHERE status = 'PENDING' AND pin_id IN (:pinIds)
            """, nativeQuery = true)
    void cancelByPinIds(List<Long> pinIds);

    @Modifying
    @Query(value = """
            UPDATE notification_push_outbox SET status = 'CANCELLED', updated_at = clock_timestamp()
            WHERE status = 'PENDING' AND type <> 'SUSPENSION'
              AND (recipient_id = :memberId OR actor_id = :memberId)
            """, nativeQuery = true)
    void cancelOrdinaryForMember(Long memberId);
}
