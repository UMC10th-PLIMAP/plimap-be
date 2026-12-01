package com.example.plimap.domain.track.repository;

import com.example.plimap.domain.track.entity.PlaceTrack;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlaceTrackRepository extends JpaRepository<PlaceTrack, Long> {

    @Query("""
            SELECT placeTrack
            FROM PlaceTrack placeTrack
            JOIN FETCH placeTrack.track
            JOIN FETCH placeTrack.place
            WHERE placeTrack.id = :placeTrackId
              AND placeTrack.deletedAt IS NULL
              AND placeTrack.place.deletedAt IS NULL
            """)
    Optional<PlaceTrack> findDetailByIdAndDeletedAtIsNull(
            @Param("placeTrackId") Long placeTrackId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT placeTrack
            FROM PlaceTrack placeTrack
            JOIN FETCH placeTrack.place
            WHERE placeTrack.id = :placeTrackId
              AND placeTrack.deletedAt IS NULL
              AND placeTrack.place.deletedAt IS NULL
            """)
    Optional<PlaceTrack> findActiveByIdForUpdate(
            @Param("placeTrackId") Long placeTrackId
    );

    // 핀 등록 시 곡 행을 잠가, 마지막 핀 삭제의 곡 정리(deletePlaceTracksWithoutPins)와 직렬화한다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PlaceTrack> findByPlace_IdAndTrack_IdAndDeletedAtIsNull(Long placeId, Long trackId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<PlaceTrack> findAllByIdInAndDeletedAtIsNullOrderByIdAsc(Collection<Long> placeTrackIds);

    // 남은(삭제되지 않은) 핀이 하나도 없는 활성 곡
    @Query("""
            select pt from PlaceTrack pt
            where pt.id in :placeTrackIds and pt.deletedAt is null
              and not exists (select 1 from Pin p where p.placeTrack = pt and p.deletedAt is null)
            """)
    List<PlaceTrack> findActiveWithoutActivePins(@Param("placeTrackIds") Collection<Long> placeTrackIds);

    // 삭제된 핀까지 포함해 핀이 한 건도 참조하지 않는 곡. 탈퇴로 핀이 하드 삭제된 곡만 해당한다.
    @Query("""
            select pt.id from PlaceTrack pt
            where pt.id in :placeTrackIds
              and not exists (select 1 from Pin p where p.placeTrack = pt)
            """)
    List<Long> findIdsWithoutAnyPin(@Param("placeTrackIds") Collection<Long> placeTrackIds);

    Optional<PlaceTrack> findFirstByPlace_IdAndTrack_IdAndDeletedAtIsNotNullOrderByIdDesc(
            Long placeId,
            Long trackId
    );

    @Query("""
        select pt
        from PlaceTrack pt
        join fetch pt.place
        where pt.id = :id
          and pt.deletedAt is null
          and pt.place.deletedAt is null
    """)
    Optional<PlaceTrack> findWithPlaceById(Long id);
}
