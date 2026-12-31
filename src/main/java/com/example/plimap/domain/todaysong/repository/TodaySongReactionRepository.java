package com.example.plimap.domain.todaysong.repository;

import com.example.plimap.domain.todaysong.entity.TodaySongReaction;
import com.example.plimap.domain.todaysong.entity.TodaySongReactionId;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TodaySongReactionRepository extends JpaRepository<TodaySongReaction, TodaySongReactionId> {

    @Modifying
    @Query(value = """
            INSERT INTO today_song_reaction (today_song_id, member_id, reaction_emoji_id, created_at, updated_at)
            VALUES (:songId, :memberId, :emoji, :now, :now)
            ON CONFLICT (today_song_id, member_id) DO NOTHING
            """, nativeQuery = true)
    int insertReaction(@Param("songId") Long songId, @Param("memberId") Long memberId,
                       @Param("emoji") String emoji, @Param("now") Instant now);

    @Modifying
    @Query(value = """
            UPDATE today_song_reaction
            SET reaction_emoji_id = :emoji, updated_at = GREATEST(updated_at, :now)
            WHERE today_song_id = :songId AND member_id = :memberId AND reaction_emoji_id <> :emoji
            """, nativeQuery = true)
    int replaceReaction(@Param("songId") Long songId, @Param("memberId") Long memberId,
                @Param("emoji") String emoji, @Param("now") Instant now);
}
