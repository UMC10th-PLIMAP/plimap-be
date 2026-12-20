package com.example.plimap.domain.admin.entity;

import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.admin.enums.AdminActionTargetType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

// 추가만 하는 로그라 수정 시각이 없어 BaseEntity 대신 createdAt만 직접 둔다(MemberFollow와 같은 예외).
@Getter
@Entity
@Table(name = "admin_action_log")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminActionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admin_id", nullable = false)
    private Long adminId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 40)
    private AdminAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    private AdminActionTargetType targetType;

    @Column(name = "target_id", nullable = false, length = 100)
    private String targetId;

    @Column(name = "target_member_id")
    private Long targetMemberId;

    @Column(name = "summary", length = 200)
    private String summary;

    @Column(name = "memo", length = 200)
    private String memo;

    @Column(name = "ip", length = 45)
    private String ip;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Builder
    private AdminActionLog(Long adminId, AdminAction action, AdminActionTargetType targetType, String targetId,
                           Long targetMemberId, String summary, String memo, String ip) {
        this.adminId = adminId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.targetMemberId = targetMemberId;
        this.summary = summary;
        this.memo = memo;
        this.ip = ip;
    }

    public static AdminActionLog create(Long adminId, AdminAction action, AdminActionTargetType targetType,
                                        Object targetId, Long targetMemberId, String summary, String memo,
                                        String ip) {
        return AdminActionLog.builder()
                .adminId(adminId)
                .action(action)
                .targetType(targetType)
                .targetId(String.valueOf(targetId))
                .targetMemberId(targetMemberId)
                .summary(summary)
                .memo(memo)
                .ip(ip)
                .build();
    }
}
