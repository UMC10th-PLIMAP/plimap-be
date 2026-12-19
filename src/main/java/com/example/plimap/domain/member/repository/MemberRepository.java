package com.example.plimap.domain.member.repository;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface MemberRepository extends JpaRepository<Member, Long> {

    boolean existsByNicknameIgnoreCaseAndDeletedAtIsNull(String nickname);

    Optional<Member> findByIdAndDeletedAtIsNull(Long id);

    Optional<Member> findByIdAndStatusAndDeletedAtIsNull(Long id, MemberStatus status);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE member SET status = 'ACTIVE', suspended_until = NULL, updated_at = :now
            WHERE id = :memberId AND deleted_at IS NULL AND status = 'SUSPENDED' AND suspended_until <= :now
            """, nativeQuery = true)
    int liftExpiredSuspension(Long memberId, Instant now);

    // 벌점 부여의 읽기-갱신 과정을 직렬화한다: 잠금 없이 읽으면 동시에 들어온 두 요청이
    // 같은 penaltyPoint를 읽어 하나의 증가가 유실될 수 있다(4점 경계에서는 자동탈퇴 캐스케이드
    // 중복 시작으로 이어짐). 다른 트랜잭션이 먼저 갱신 중이면 커밋될 때까지 대기한다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.id = :memberId and m.deletedAt is null")
    Optional<Member> findByIdAndDeletedAtIsNullForUpdate(@Param("memberId") Long memberId);

    // 현재 탈퇴는 회원을 하드 삭제하므로 WITHDRAWN 회원은 이전 정책(소프트 삭제)으로 탈퇴한 회원뿐이다.
    @Query("select m.id from Member m where m.status = com.example.plimap.domain.member.enums.MemberStatus.WITHDRAWN")
    List<Long> findLegacyWithdrawnIds();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.id = :memberId and m.status = com.example.plimap.domain.member.enums.MemberStatus.WITHDRAWN")
    Optional<Member> findLegacyWithdrawnByIdForUpdate(@Param("memberId") Long memberId);

    @Modifying
    @Query("""
        update Member m
        set m.reportCount = m.reportCount + 1
        where m.id = :memberId
    """)
    void increaseReportCount(Long memberId);

    // reportCount > 0 조건으로 감소 후에도 chk_member_report_count(>= 0) 제약을 항상 만족시킨다.
    @Modifying
    @Query("""
        update Member m
        set m.reportCount = m.reportCount - 1
        where m.id = :memberId and m.reportCount > 0
    """)
    void decreaseReportCount(Long memberId);

    // 프로필 사진 업로드 저장. 읽은 뒤 스토리지 업로드 사이에 회원이 바뀌었으면(관리자 벌점 등) 0을 반환하고,
    // 엔티티 전체를 저장하지 않아 그사이 바뀐 닉네임·벌점·상태를 덮어쓰지 않는다.
    // 업로드는 트랜잭션 없이 실행되므로 이 갱신만 짧은 트랜잭션으로 처리한다.
    @Transactional
    @Modifying
    @Query("""
        update Member m
        set m.profileImageObjectKey = :newKey, m.updatedAt = :now
        where m.id = :memberId and m.deletedAt is null and m.status = :expectedStatus
          and coalesce(m.profileImageObjectKey, '') = :expectedKey
    """)
    int replaceProfileImageObjectKeyIfUnchanged(@Param("memberId") Long memberId,
                                                @Param("expectedStatus") MemberStatus expectedStatus,
                                                @Param("expectedKey") String expectedKey,
                                                @Param("newKey") String newKey,
                                                @Param("now") Instant now);

    // 아래 두 갱신은 해당 컬럼만 바꾼다. 엔티티 전체를 저장하면 그사이 커밋된 벌점·정지를 되돌릴 수 있다(ADM-05).
    @Modifying
    @Query("update Member m set m.lastActiveAt = :now where m.id = :memberId")
    void updateLastActiveAt(@Param("memberId") Long memberId, @Param("now") Instant now);

    @Modifying
    @Query("""
        update Member m
        set m.internal = :internal
        where m.id = :memberId and m.deletedAt is null
          and m.status <> com.example.plimap.domain.member.enums.MemberStatus.WITHDRAWN
    """)
    int updateInternal(@Param("memberId") Long memberId, @Param("internal") boolean internal);

    // 탈퇴 하드 삭제(정책 2-2). 팔로우·차단·소셜 계정 등은 DB의 ON DELETE CASCADE로 함께 지워진다.
    @Modifying
    @Query("delete from Member m where m.id = :memberId")
    void hardDeleteById(Long memberId);

    // 대시보드 실사용자 수(ADM-01): 탈퇴·삭제·내부 계정·관리자를 뺀다. 전체는 joinedFrom에 아주 이른 시각을 준다.
    @Query("""
            select count(m) from Member m
            where m.deletedAt is null
              and m.status <> com.example.plimap.domain.member.enums.MemberStatus.WITHDRAWN
              and m.internal = false
              and m.role <> com.example.plimap.domain.member.enums.MemberRole.ADMIN
              and m.createdAt >= :joinedFrom
            """)
    long countRealMembersJoinedSince(@Param("joinedFrom") Instant joinedFrom);

    // 지금 정지 중인 실사용자 수. 정지가 끝났지만 아직 풀리지 않은(다음 요청 때 풀리는) 회원은 뺀다.
    @Query("""
            select count(m) from Member m
            where m.deletedAt is null
              and m.status = com.example.plimap.domain.member.enums.MemberStatus.SUSPENDED
              and m.suspendedUntil > :now
              and m.internal = false
              and m.role <> com.example.plimap.domain.member.enums.MemberRole.ADMIN
            """)
    long countSuspendedRealMembers(@Param("now") Instant now);
}
