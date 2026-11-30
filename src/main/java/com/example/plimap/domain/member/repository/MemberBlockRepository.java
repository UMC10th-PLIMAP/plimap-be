package com.example.plimap.domain.member.repository;

import com.example.plimap.domain.member.entity.MemberBlock;
import com.example.plimap.domain.member.entity.MemberBlockId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberBlockRepository extends JpaRepository<MemberBlock, MemberBlockId> {

    // 내가 차단했든 상대가 나를 차단했든 둘 중 하나라도 있으면 true
    @Query("""
            SELECT COUNT(mb) > 0 FROM MemberBlock mb
            WHERE (mb.id.blockerId = :a AND mb.id.blockedId = :b)
               OR (mb.id.blockerId = :b AND mb.id.blockedId = :a)
            """)
    boolean existsBetween(@Param("a") Long a, @Param("b") Long b);

    @Query("""
            SELECT mb FROM MemberBlock mb JOIN FETCH mb.blocked
            WHERE mb.id.blockerId = :blockerId
            AND mb.blocked.deletedAt IS NULL
            """)
    List<MemberBlock> findAllByBlockerId(@Param("blockerId") Long blockerId);

    @Modifying
    @Query(value = """
            INSERT INTO member_block (blocker_id, blocked_id, source)
            VALUES (:blockerId, :blockedId, :source)
            ON CONFLICT (blocker_id, blocked_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("blockerId") Long blockerId, @Param("blockedId") Long blockedId, @Param("source") String source);

    long deleteByIdBlockerIdAndIdBlockedId(Long blockerId, Long blockedId);

    // Member가 soft delete라 FK ON DELETE CASCADE가 실행되지 않으므로 탈퇴 시 직접 지운다.
    @Modifying
    @Query("DELETE FROM MemberBlock mb WHERE mb.id.blockerId = :memberId OR mb.id.blockedId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
