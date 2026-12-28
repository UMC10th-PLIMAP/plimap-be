package com.example.plimap.domain.todaysong.repository;

import com.example.plimap.domain.todaysong.entity.TodaySongReaction;
import com.example.plimap.domain.todaysong.entity.TodaySongReactionId;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TodaySongReactionRepository extends JpaRepository<TodaySongReaction, TodaySongReactionId> {

    // 최초 반응 순서를 보존하고 같은 요청의 재전송은 수정 시각도 바꾸지 않는다.
    @Modifying
    @Query(value = """
            INSERT INTO today_song_reaction (today_song_id, member_id, reaction_emoji_id, created_at, updated_at)
            VALUES (:songId, :memberId, :emoji, :now, :now)
            ON CONFLICT (today_song_id, member_id) DO UPDATE
            SET reaction_emoji_id = EXCLUDED.reaction_emoji_id,
                updated_at = GREATEST(today_song_reaction.updated_at, EXCLUDED.updated_at)
            WHERE today_song_reaction.reaction_emoji_id <> EXCLUDED.reaction_emoji_id
            """, nativeQuery = true)
    void upsert(@Param("songId") Long songId, @Param("memberId") Long memberId,
                @Param("emoji") String emoji, @Param("now") Instant now);
}
