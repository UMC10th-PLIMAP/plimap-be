package com.example.plimap.domain.todaysong.repository;

import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.enums.TodaySongStatus;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TodaySongRepository extends JpaRepository<TodaySong, Long> {

    @Query("select song.member.id from TodaySong song where song.id = :songId")
    Optional<Long> findOwnerId(@Param("songId") Long songId);

    boolean existsByMember_IdAndStatusAndExpiresAtAfter(Long memberId, TodaySongStatus status, Instant now);

    boolean existsByMember_IdAndStatusAndArchivedAtGreaterThanEqual(
            Long memberId, TodaySongStatus status, Instant dayStart
    );

    @EntityGraph(attributePaths = {"track", "moodEmoji"})
    Optional<TodaySong> findFirstByMember_IdAndStatusAndExpiresAtAfterOrderByCreatedAtDescIdDesc(
            Long memberId, TodaySongStatus status, Instant now
    );
}
