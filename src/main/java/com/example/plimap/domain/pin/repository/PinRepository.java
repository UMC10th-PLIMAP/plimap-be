package com.example.plimap.domain.pin.repository;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.pin.dto.PinLocationRow;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.entity.PlaceTrack;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PinRepository extends JpaRepository<Pin, Long> {
    Boolean existsByMemberAndPlaceAndDeletedAtIsNull(Member member, Place place);
    Optional<Pin> findByIdAndDeletedAtIsNull(Long id);

    // 같은 핀을 동시에 벌점 처리하면 먼저 커밋한 요청만 반영한다. 나중 요청은 잠금을 기다린 뒤
    // 삭제된 핀을 찾지 못해 404가 된다(ADM-03).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pin p where p.id = :pinId and p.deletedAt is null")
    Optional<Pin> findByIdAndDeletedAtIsNullForUpdate(@Param("pinId") Long pinId);

    // 삭제된 핀도 등록 기록으로 센다(정책 2-4: 삭제해도 그날 등록 횟수는 돌아오지 않음).
    boolean existsByMember_IdAndRegisteredOn(Long memberId, LocalDate registeredOn);

    @Query("select p.id from Pin p where p.member.id = :memberId")
    List<Long> findIdsByMemberId(Long memberId);

    @Query("""
            select new com.example.plimap.domain.pin.dto.PinLocationRow(p.id, p.placeTrack.id)
            from Pin p where p.member.id = :memberId
            """)
    List<PinLocationRow> findLocationsByMemberId(Long memberId);

    @Modifying
    @Query("delete from Pin p where p.member.id = :memberId")
    void deleteByMemberId(Long memberId);

    @Modifying
    @Query("""
        update Pin p
        set p.likeCount = p.likeCount + 1
        where p.id = :pinId
    """)
    void increaseLikeCount(Long pinId);

    @Modifying
    @Query("""
        update Pin p
        set p.likeCount = p.likeCount - 1
        where p.id = :pinId
    """)
    void decreaseLikeCount(Long pinId);

    @Modifying
    @Query("""
        update Pin p
        set p.reportCount = p.reportCount + 1
        where p.id = :pinId
    """)
    void increaseReportCount(Long pinId);

    @Query("select p.reportCount from Pin p where p.id = :pinId")
    Integer findReportCountById(Long pinId);

    // reportCount > 0 조건으로 감소 후에도 chk_pin_report_count(>= 0) 제약을 항상 만족시킨다.
    // 관리자가 이미 reportCount를 0으로 리셋한 뒤 그 신고 row가 뒤늦게 삭제되는 경우에도 안전하다.
    @Modifying
    @Query("""
        update Pin p
        set p.reportCount = p.reportCount - 1
        where p.id = :pinId and p.reportCount > 0
    """)
    void decreaseReportCount(Long pinId);

    @Query("""
        SELECT p.likeCount
        FROM Pin p
        WHERE p.id = :pinId
          AND p.deletedAt IS NULL
    """)
    Integer findLikeCountById(Long pinId);

    // 대시보드 일별 핀 등록 수(ADM-01). 핀이 삭제(탈퇴 시 하드 삭제)돼도 줄지 않게 등록할 때 따로 더한다.
    @Modifying
    @Query(value = """
            INSERT INTO pin_daily_count (registered_on, pin_count) VALUES (:day, 1)
            ON CONFLICT (registered_on) DO UPDATE SET pin_count = pin_daily_count.pin_count + 1
            """, nativeQuery = true)
    void incrementDailyCount(@Param("day") LocalDate day);

    // 결과는 [등록일, 수] 쌍이다.
    @Query(value = """
            SELECT registered_on, pin_count FROM pin_daily_count
            WHERE registered_on BETWEEN :from AND :to
            """, nativeQuery = true)
    List<Object[]> countRegisteredByDay(@Param("from") LocalDate from, @Param("to") LocalDate to);

    // 곡의 활성 핀 수(ADM-07 곡 상세)
    @Query("select count(p) from Pin p where p.deletedAt is null and p.placeTrack.track.id = :trackId")
    long countActiveByTrackId(@Param("trackId") Long trackId);
}
