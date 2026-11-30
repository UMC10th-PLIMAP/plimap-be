package com.example.plimap.domain.home.repository;

import com.example.plimap.domain.home.entity.WeeklyTrackRankingSnapshot;
import java.time.LocalDate;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface WeeklyTrackRankingSnapshotRepository extends JpaRepository<WeeklyTrackRankingSnapshot, Long> {

    Optional<WeeklyTrackRankingSnapshot> findByBaseDate(LocalDate baseDate);

    Optional<WeeklyTrackRankingSnapshot> findFirstByOrderByBaseDateDesc();

    /** 빈 결과 재집계도 행을 갱신하여 오래된 REPEATABLE READ 스냅샷의 쓰기 충돌을 감지한다. */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("update WeeklyTrackRankingSnapshot snapshot set snapshot.updatedAt = :updatedAt where snapshot.id = :snapshotId")
    int updateAggregationTimestamp(@Param("snapshotId") Long snapshotId, @Param("updatedAt") Instant updatedAt);
}
