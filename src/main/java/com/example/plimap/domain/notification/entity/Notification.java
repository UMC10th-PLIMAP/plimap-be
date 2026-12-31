package com.example.plimap.domain.notification.entity;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.enums.ReactionEmoji;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SourceType;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "notification")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    private static final Set<Integer> SAVE_MILESTONES = Set.of(5, 10, 50, 100);

    // 전역 Auditing과 분리하여 native 좋아요 INSERT와 동일한 DB 시간원을 사용한다.
    @CreationTimestamp(source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp(source = SourceType.DB)
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "recipient_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_notification_recipient"))
    private Member recipient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "actor_id",
            foreignKey = @ForeignKey(name = "fk_notification_actor"))
    private Member actor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "pin_id",
            foreignKey = @ForeignKey(name = "fk_notification_pin"))
    private Pin pin;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "today_song_id", foreignKey = @ForeignKey(name = "fk_notification_today_song"))
    private TodaySong todaySong;

    @Enumerated(EnumType.STRING)
    @Column(name = "reaction_emoji_id", length = 32)
    private ReactionEmoji reactionEmoji;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private NotificationType type;

    @Column(name = "actor_count", nullable = false)
    private int actorCount = 1;

    @Column(name = "save_count")
    private Integer saveCount;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Column(name = "read_at")
    private Instant readAt;

    @Builder
    private Notification(Member recipient, Member actor, Pin pin, NotificationType type, Integer saveCount) {
        validateTarget(actor, pin, type, saveCount);

        this.recipient = recipient;
        this.actor = actor;
        this.pin = pin;
        this.type = type;
        this.saveCount = saveCount;
    }

    public static Notification create(Member recipient, Member actor, Pin pin, NotificationType type) {
        return create(recipient, actor, pin, type, null);
    }

    public static Notification create(Member recipient, Member actor, Pin pin, NotificationType type, Integer saveCount) {
        return Notification.builder()
                .recipient(recipient)
                .actor(actor)
                .pin(pin)
                .type(type)
                .saveCount(saveCount)
                .build();
    }

    private static void validateTarget(Member actor, Pin pin, NotificationType type, Integer saveCount) {
        if (type == NotificationType.TODAY_SONG_REACTION) {
            throw new IllegalArgumentException("오늘의 곡 반응 알림은 곡별로 집계해야 합니다.");
        }
        boolean requiresActor = switch (type) {
            case FOLLOW, PIN_CREATED, PIN_LIKED, PIN_SAVED -> true;
            default -> false;
        };
        if (requiresActor != (actor != null)) {
            throw new IllegalArgumentException("알림 유형과 행위자 존재 여부가 일치하지 않습니다.");
        }
        boolean requiresPin = switch (type) {
            case PIN_CREATED, PIN_LIKED, PIN_SAVED, PIN_SAVE_MILESTONE -> true;
            default -> false;
        };
        if (requiresPin != (pin != null)) {
            throw new IllegalArgumentException("알림 유형과 대상 PIN 존재 여부가 일치하지 않습니다.");
        }
        if (type == NotificationType.PIN_SAVE_MILESTONE
                ? saveCount == null || !SAVE_MILESTONES.contains(saveCount)
                : saveCount != null) {
            throw new IllegalArgumentException("알림 유형에 맞는 저장 마일스톤 인원이 필요합니다.");
        }
    }

    public boolean isRead() {
        return readAt != null;
    }
}
