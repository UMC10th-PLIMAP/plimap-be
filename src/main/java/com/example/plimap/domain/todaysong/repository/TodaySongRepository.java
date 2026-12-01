package com.example.plimap.domain.todaysong.repository;

import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.enums.MoodEmoji;
import com.example.plimap.domain.todaysong.enums.TodaySongStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TodaySongRepository extends JpaRepository<TodaySong, Long> {

    @Query("""
            select song.moodEmoji from TodaySong song
            where song.member.id = :memberId and song.status <> :excludedStatus
            group by song.moodEmoji
            order by max(song.createdAt) desc, song.moodEmoji asc
            """)
    List<MoodEmoji> findRecentMoodEmojis(
            @Param("memberId") Long memberId,
            @Param("excludedStatus") TodaySongStatus excludedStatus,
            Pageable pageable
    );

    boolean existsByMember_IdAndStatusAndExpiresAtAfter(Long memberId, TodaySongStatus status, Instant now);

    boolean existsByMember_IdAndStatusAndArchivedAtGreaterThanEqual(
            Long memberId, TodaySongStatus status, Instant dayStart
    );

    @EntityGraph(attributePaths = "track")
    Optional<TodaySong> findFirstByMember_IdAndStatusAndExpiresAtAfterOrderByCreatedAtDescIdDesc(
            Long memberId, TodaySongStatus status, Instant now
    );

    @EntityGraph(attributePaths = {"member", "track"})
    @Query("""
            select song from TodaySong song
            where song.id = :id and song.status = :status and song.expiresAt > :now
              and song.member.status = :memberStatus and song.member.deletedAt is null
            """)
    Optional<TodaySong> findVisibleById(
            @Param("id") Long id,
            @Param("status") TodaySongStatus status,
            @Param("now") Instant now,
            @Param("memberStatus") MemberStatus memberStatus
    );
}
