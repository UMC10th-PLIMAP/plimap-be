package com.example.plimap.domain.home.repository;

import com.example.plimap.domain.home.entity.WeeklyTrackRankingSnapshot;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WeeklyTrackRankingSnapshotRepository extends JpaRepository<WeeklyTrackRankingSnapshot, Long> {

    Optional<WeeklyTrackRankingSnapshot> findByBaseDate(LocalDate baseDate);

    Optional<WeeklyTrackRankingSnapshot> findFirstByOrderByBaseDateDesc();
}
