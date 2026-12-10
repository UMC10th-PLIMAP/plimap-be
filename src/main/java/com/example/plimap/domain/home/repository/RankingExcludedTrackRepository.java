package com.example.plimap.domain.home.repository;

import com.example.plimap.domain.home.entity.RankingExcludedTrack;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RankingExcludedTrackRepository extends JpaRepository<RankingExcludedTrack, Long> {

    @EntityGraph(attributePaths = "track")
    List<RankingExcludedTrack> findAllByOrderByCreatedAtDesc();

    @Modifying
    @Query(value = """
            INSERT INTO ranking_excluded_track(track_id, admin_id, reason, created_at)
            VALUES (:trackId, :adminId, :reason, :createdAt)
            ON CONFLICT (track_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("trackId") Long trackId, @Param("adminId") Long adminId,
                       @Param("reason") String reason, @Param("createdAt") Instant createdAt);

    @Modifying
    @Query("delete from RankingExcludedTrack e where e.trackId = :trackId")
    int deleteByTrackId(@Param("trackId") Long trackId);
}
