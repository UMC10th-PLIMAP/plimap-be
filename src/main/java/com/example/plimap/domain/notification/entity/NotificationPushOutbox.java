package com.example.plimap.domain.notification.entity;

import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.enums.PushOutboxStatus;
import com.example.plimap.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "notification_push_outbox")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationPushOutbox extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long recipientId;

    private Long actorId;
    private Long pinId;
    private Long notificationId;
    private Integer reactionTier;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private NotificationChannelPolicy type;

    @Column(nullable = false)
    private UUID eventId;

    @Column(nullable = false, length = 100)
    private String deduplicationKey;

    @Column(nullable = false)
    private Instant availableAt;

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(length = 30)
    private String admissionBlockReason;

    private Instant admissionBlockedAt;

    private Long digestParentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PushOutboxStatus status;
}
