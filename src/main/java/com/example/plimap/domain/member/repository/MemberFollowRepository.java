package com.example.plimap.domain.member.repository;

import com.example.plimap.domain.member.entity.MemberFollow;
import com.example.plimap.domain.member.entity.MemberFollowId;
import com.example.plimap.domain.member.enums.MemberStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberFollowRepository extends JpaRepository<MemberFollow, MemberFollowId> {

    @Query("""
            SELECT mf FROM MemberFollow mf JOIN FETCH mf.follower
            WHERE mf.id.followingId = :followingId
            AND mf.follower.status = :status
            AND mf.follower.deletedAt IS NULL
            """)
    List<MemberFollow> findAllByIdFollowingId(
            @Param("followingId") Long followingId,
            @Param("status") MemberStatus status);

    @Modifying
    @Query(value = """
            UPDATE member_follow SET notification_event_id = :eventId, notification_event_at = clock_timestamp()
            WHERE follower_id = :actorId AND following_id = :recipientId
            """, nativeQuery = true)
    void recordNotificationEvent(Long actorId, Long recipientId, UUID eventId);

    long deleteByIdFollowerIdAndIdFollowingId(Long followerId, Long followingId);

    @Modifying
    @Query("DELETE FROM MemberFollow mf WHERE mf.id.followerId = :followerId")
    long deleteByIdFollowerId(@Param("followerId") Long followerId);

    @Modifying
    @Query("DELETE FROM MemberFollow mf WHERE mf.id.followingId = :followingId")
    long deleteByIdFollowingId(@Param("followingId") Long followingId);

    long countByIdFollowerId(Long followerId);

    long countByIdFollowingId(Long followingId);
}
