package com.example.plimap.domain.todaysong.repository;

import com.example.plimap.domain.todaysong.entity.TodaySongView;
import com.example.plimap.domain.todaysong.entity.TodaySongViewId;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TodaySongViewRepository extends JpaRepository<TodaySongView, TodaySongViewId> {

    @Modifying
    @Query(value = """
            INSERT INTO today_song_view (today_song_id, viewer_id, viewed_at)
            VALUES (:todaySongId, :viewerId, :viewedAt)
            ON CONFLICT (today_song_id, viewer_id) DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(@Param("todaySongId") Long todaySongId, @Param("viewerId") Long viewerId,
                        @Param("viewedAt") Instant viewedAt);

    @Query("""
            SELECT v.id.todaySongId
            FROM TodaySongView v
            WHERE v.id.viewerId = :viewerId AND v.id.todaySongId IN :todaySongIds
            """)
    Set<Long> findViewedSongIds(@Param("viewerId") Long viewerId,
                                @Param("todaySongIds") Collection<Long> todaySongIds);
}
