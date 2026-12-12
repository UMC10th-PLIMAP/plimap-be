package com.example.plimap.domain.notification.repository;

import com.example.plimap.domain.notification.entity.NotificationPushOutbox;
import java.time.Instant;
import java.util.UUID;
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
                 :availableAt, :expiresAt, 'PENDING', :availableAt, :availableAt)
            ON CONFLICT ON CONSTRAINT uk_notification_push_outbox_dedup DO NOTHING
            """, nativeQuery = true)
    int insertCandidate(Long recipientId, Long actorId, Long pinId, String type, UUID eventId,
                        String key, Instant availableAt, Instant expiresAt);

    @Modifying
    @Query(value = """
            UPDATE notification_push_outbox
               SET notification_id = :notificationId
             WHERE deduplication_key = :key
            """, nativeQuery = true)
    void attachNotification(String key, Long notificationId);
}
