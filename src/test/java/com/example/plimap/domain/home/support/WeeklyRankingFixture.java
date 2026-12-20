package com.example.plimap.domain.home.support;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

public class WeeklyRankingFixture {

    private final JdbcTemplate jdbc;

    public WeeklyRankingFixture(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long track() {
        return jdbc.queryForObject("""
                INSERT INTO track(provider, provider_track_id, title, artist_name)
                VALUES ('YOUTUBE', ?, '동일 제목', '동일 가수') RETURNING id
                """, Long.class, UUID.randomUUID().toString());
    }

    public long place(String code, String name) {
        return jdbc.queryForObject("""
                INSERT INTO place(name, address, source, location, administrative_region_code, eup_myeon_dong)
                VALUES ('테스트 장소', '테스트 주소', 'MAP_SELECTION',
                        ST_SetSRID(ST_MakePoint(127, 37), 4326), ?, ?) RETURNING id
                """, Long.class, code, name);
    }

    public long pin(long trackId, long placeId, Instant createdAt, int likes, int clip) {
        Long placeTrackId = jdbc.query("""
                SELECT id FROM place_track WHERE place_id = ? AND track_id = ? AND deleted_at IS NULL
                """, (rs, n) -> rs.getLong(1), placeId, trackId).stream().findFirst().orElse(null);
        if (placeTrackId == null) {
            placeTrackId = jdbc.queryForObject("""
                    INSERT INTO place_track(place_id, track_id, public_pin_count, like_count)
                    VALUES (?, ?, 9999, 9999) RETURNING id
                    """, Long.class, placeId, trackId);
        }
        Long memberId = jdbc.queryForObject("INSERT INTO member DEFAULT VALUES RETURNING id", Long.class);
        return jdbc.queryForObject("""
                INSERT INTO pin(member_id, place_id, place_track_id, clip_start_ms, like_count, created_at, is_feed_public)
                VALUES (?, ?, ?, ?, ?, ?, false) RETURNING id
                """, Long.class, memberId, placeId, placeTrackId, clip, likes, Timestamp.from(createdAt));
    }
}
