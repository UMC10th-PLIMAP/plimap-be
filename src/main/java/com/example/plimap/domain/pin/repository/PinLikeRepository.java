package com.example.plimap.domain.pin.repository;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.entity.PinLike;
import com.example.plimap.domain.pin.entity.PinLikeId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PinLikeRepository extends JpaRepository<PinLike, PinLikeId> {
    Optional<PinLike> findByPinAndMember(Pin pin, Member member);

    @Query("select pl.pin.id from PinLike pl where pl.member.id = :memberId")
    List<Long> findPinIdsByMemberId(Long memberId);

    @Modifying
    @Query("delete from PinLike pl where pl.member.id = :memberId")
    void deleteByMemberId(Long memberId);

    @Modifying
    @Query(value = """
        INSERT INTO pin_like (pin_id, member_id, notification_event_id, created_at, updated_at)
        VALUES (:pinId, :memberId, :eventId, clock_timestamp(), clock_timestamp())
        ON CONFLICT (pin_id, member_id) DO NOTHING;
    """, nativeQuery = true)
    int insertIfAbsent(Long pinId, Long memberId, UUID eventId);

    @Modifying
    @Query(value = """
    DELETE FROM pin_like
    WHERE pin_id = :pinId
      AND member_id = :memberId
    """, nativeQuery = true)
    int deleteByPinIdAndMemberId(Long pinId, Long memberId);

    // 두 회원이 서로의 핀에 누른 좋아요를 지우고, 지운 만큼 pin.like_count를 한 문장에서 보정한다(차단 시 사용).
    // 한 핀의 작성자는 한 명이므로 핀마다 지워지는 좋아요는 최대 1건이라 -1로 충분하다.
    @Modifying
    @Query(value = """
    WITH deleted AS (
        DELETE FROM pin_like pl
        USING pin p
        WHERE pl.pin_id = p.id
          AND ((pl.member_id = :a AND p.member_id = :b)
            OR (pl.member_id = :b AND p.member_id = :a))
        RETURNING pl.pin_id
    )
    UPDATE pin SET like_count = like_count - 1
    WHERE id IN (SELECT pin_id FROM deleted)
    """, nativeQuery = true)
    int deleteMutualLikesAndDecreaseCount(Long a, Long b);
}
