package com.example.plimap.domain.member.entity;

import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 탈퇴 통계용 기록. 추가만 하고 수정하지 않아 BaseEntity 대신 탈퇴 시각만 둔다.
// 회원과 연결하지 않으므로 회원 하드 삭제 뒤에도 남는다.
@Getter
@Entity
@Table(name = "member_withdrawal_record")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberWithdrawalRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 20)
    private WithdrawnBanReason reason;

    @Column(name = "withdrawn_at", nullable = false, updatable = false)
    private Instant withdrawnAt;

    private MemberWithdrawalRecord(WithdrawnBanReason reason, Instant withdrawnAt) {
        this.reason = reason;
        this.withdrawnAt = withdrawnAt;
    }

    public static MemberWithdrawalRecord create(WithdrawnBanReason reason, Instant withdrawnAt) {
        return new MemberWithdrawalRecord(reason, withdrawnAt);
    }
}
