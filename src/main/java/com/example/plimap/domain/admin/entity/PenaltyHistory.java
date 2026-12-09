package com.example.plimap.domain.admin.entity;

import com.example.plimap.domain.admin.enums.PenaltySanction;
import com.example.plimap.domain.admin.enums.PenaltyTargetType;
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

// 추가만 하는 이력이라 수정 시각이 없어 BaseEntity 대신 createdAt만 직접 둔다(AdminActionLog와 같은 예외).
// 회원 삭제는 DB의 ON DELETE CASCADE로 처리하므로 Member 연관관계 대신 ID만 둔다.
@Getter
@Entity
@Table(name = "penalty_history")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PenaltyHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 10)
    private PenaltyTargetType targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "point_after", nullable = false)
    private int pointAfter;

    @Enumerated(EnumType.STRING)
    @Column(name = "sanction", nullable = false, length = 20)
    private PenaltySanction sanction;

    @Column(name = "admin_id", nullable = false)
    private Long adminId;

    @Column(name = "memo", length = 200)
    private String memo;

    // 핀 벌점으로 함께 삭제된 신고 수. 회원 상세의 처리 완료 신고 수에 더한다.
    @Column(name = "resolved_report_count", nullable = false)
    private int resolvedReportCount;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Builder
    private PenaltyHistory(Long memberId, PenaltyTargetType targetType, Long targetId, int pointAfter,
                           PenaltySanction sanction, Long adminId, String memo, int resolvedReportCount) {
        this.memberId = memberId;
        this.targetType = targetType;
        this.targetId = targetId;
        this.pointAfter = pointAfter;
        this.sanction = sanction;
        this.adminId = adminId;
        this.memo = memo;
        this.resolvedReportCount = resolvedReportCount;
    }

    public static PenaltyHistory create(Long memberId, PenaltyTargetType targetType, Long targetId, int pointAfter,
                                        PenaltySanction sanction, Long adminId, String memo) {
        return create(memberId, targetType, targetId, pointAfter, sanction, adminId, memo, 0);
    }

    public static PenaltyHistory create(Long memberId, PenaltyTargetType targetType, Long targetId, int pointAfter,
                                        PenaltySanction sanction, Long adminId, String memo,
                                        int resolvedReportCount) {
        return PenaltyHistory.builder()
                .memberId(memberId)
                .targetType(targetType)
                .targetId(targetId)
                .pointAfter(pointAfter)
                .sanction(sanction)
                .adminId(adminId)
                .memo(memo)
                .resolvedReportCount(resolvedReportCount)
                .build();
    }
}
