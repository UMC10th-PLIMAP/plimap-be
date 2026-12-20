package com.example.plimap.domain.member.entity;

import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.global.entity.SoftDeleteEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "member")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member extends SoftDeleteEntity {

    private static final int AUTO_WITHDRAWAL_THRESHOLD = 4;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nickname", length = 30)
    private String nickname;

    @Column(name = "name", length = 7)
    private String name;

    @Column(name = "introduction", length = 100)
    private String introduction;

    @Column(name = "profile_image_object_key", length = 500)
    private String profileImageObjectKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private MemberStatus status;

    @Column(name = "onboarding_completed_at")
    private Instant onboardingCompletedAt;

    @Column(name = "penalty_point", nullable = false)
    private Integer penaltyPoint = 0;

    @Column(name = "suspended_until")
    private Instant suspendedUntil;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private MemberRole role;

    @Column(name = "report_count", nullable = false)
    private Integer reportCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_penalty_category")
    private ReportCategory lastPenaltyCategory;

    @Column(name = "last_penalty_detail")
    private String lastPenaltyDetail;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_penalty_period")
    private SuspensionPeriod lastPenaltyPeriod;

    // 두 컬럼은 전용 UPDATE(MemberRepository.updateInternal·updateLastActiveAt)로만 바꾼다.
    // updatable = false로 엔티티 저장(프로필 수정·벌점 등)이 오래된 값으로 되돌리지 않게 한다.
    @Column(name = "is_internal", nullable = false, updatable = false)
    private boolean internal = false;

    @Column(name = "last_active_at", updatable = false)
    private Instant lastActiveAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "representative_track_id",
            nullable = true,
            foreignKey = @ForeignKey(name = "fk_member_representative_track_id"))
    private Track track;

    @Builder
    private Member(String nickname, String name, String introduction,
                    String profileImageObjectKey, MemberStatus status,
                    MemberRole role) {
        this.nickname = nickname;
        this.name = name;
        this.introduction = introduction;
        this.profileImageObjectKey = profileImageObjectKey;
        this.status = status != null ? status : MemberStatus.ACTIVE;
        this.role = role != null ? role : MemberRole.USER;
    }

    public static Member create(MemberRole role) {
        return Member.builder()
                .role(role)
                .build();
    }

    public void grantAdmin() {
        this.role = MemberRole.ADMIN;
    }

    public boolean isTester() {
        return this.role == MemberRole.TESTER;
    }

    public boolean isOnboarded() {
        return onboardingCompletedAt != null;
    }

    public void completeOnboarding(String nickname) {
        this.nickname = nickname;
        this.onboardingCompletedAt = Instant.now();
    }

    public void updateProfile(String nickname, String name, String introduction) {
        if (nickname != null) {
            this.nickname = nickname;
        }
        if (name != null) {
            this.name = name.isEmpty() ? null : name;
        }
        if (introduction != null) {
            this.introduction = introduction;
        }
    }

    public void removeProfileImage() {
        this.profileImageObjectKey = null;
    }

    // 자동 탈퇴 대상이면 true를 반환한다. 탈퇴는 하드 삭제라 호출 측(MemberWithdrawalCommandService)이 처리한다.
    public boolean applySanction(SuspensionPeriod period, ReportCategory reasonCategory, String reasonDetail) {
        this.penaltyPoint += 1;
        this.lastPenaltyCategory = reasonCategory;
        this.lastPenaltyDetail = reasonDetail;
        this.lastPenaltyPeriod = period;

        if (period.isPermanent() || penaltyPoint >= AUTO_WITHDRAWAL_THRESHOLD) {
            return true;
        }
        this.status = MemberStatus.SUSPENDED;
        // 정지 중 받은 제재가 기존 정지 종료 시각을 앞당기지 않게 더 늦은 쪽을 유지한다.
        Instant until = Instant.now().plus(period.getDuration());
        if (this.suspendedUntil == null || until.isAfter(this.suspendedUntil)) {
            this.suspendedUntil = until;
        }
        return false;
    }

    // 벌점 단계에 따라 정지 기간을 정한다(정책 1-6): 1점 1일, 2점 3일, 3점 5일, 4점 자동 탈퇴.
    public boolean applyPenalty(ReportCategory reasonCategory, String reasonDetail) {
        SuspensionPeriod period = switch (penaltyPoint + 1) {
            case 1 -> SuspensionPeriod.ONE_DAY;
            case 2 -> SuspensionPeriod.THREE_DAYS;
            case 3 -> SuspensionPeriod.FIVE_DAYS;
            default -> SuspensionPeriod.PERMANENT;
        };
        return applySanction(period, reasonCategory, reasonDetail);
    }

    // 프로필 벌점(정책 1-6): 사진·자기소개를 지우고 닉네임을 바꾼다. 정지가 풀려도 복구하지 않는다.
    public void penalizeProfile(String newNickname) {
        this.profileImageObjectKey = null;
        this.introduction = null;
        replaceNicknameForPenalty(newNickname);
    }

    public void liftSuspension() {
        this.status = MemberStatus.ACTIVE;
        this.suspendedUntil = null;
    }

    public void replaceNicknameForPenalty(String newNickname) {
        this.nickname = newNickname;
        this.reportCount = 0;
    }

    public void resetReportCount() {
        this.reportCount = 0;
    }

    public void regenerateNickname(String newNickname) {
        this.nickname = newNickname;
    }

    public boolean isSuspensionExpired() {
        return isSuspensionExpiredAt(Instant.now());
    }

    public boolean isSuspensionExpiredAt(Instant now) {
        return status == MemberStatus.SUSPENDED
                && suspendedUntil != null
                && !suspendedUntil.isAfter(now);
    }
}
