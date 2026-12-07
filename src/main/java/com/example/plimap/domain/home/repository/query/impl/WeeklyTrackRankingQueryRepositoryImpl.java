package com.example.plimap.domain.home.repository.query.impl;

import com.example.plimap.domain.home.dto.WeeklyTrackRankingAggregate;
import com.example.plimap.domain.home.dto.WeeklyTrackRankingPeriod;
import com.example.plimap.domain.home.repository.query.WeeklyTrackRankingQueryRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class WeeklyTrackRankingQueryRepositoryImpl implements WeeklyTrackRankingQueryRepository {

    // PostgreSQL CTE / DISTINCT ON으로 상위 9곡의 대표 지역과 대표 핀까지 한 번에 조회한다.
    // 모든 단계가 같은 active_pins를 사용하므로 기간/숨김 조건이 달라지지 않는다.
    static final String AGGREGATE_SQL = """
            WITH active_pins AS MATERIALIZED (
                SELECT p.id, pt.track_id, p.place_id, p.created_at, p.like_count, p.clip_start_ms,
                       pl.administrative_region_code, pl.eup_myeon_dong
                FROM pin p
                JOIN place_track pt ON pt.id = p.place_track_id
                JOIN place pl ON pl.id = p.place_id
                JOIN member m ON m.id = p.member_id
                WHERE p.created_at >= :startInclusive AND p.created_at < :endExclusive
                  AND p.deleted_at IS NULL
                  AND pt.deleted_at IS NULL
                  AND pl.deleted_at IS NULL
                  AND p.report_count < 10
                  AND m.report_count < 10
                  AND NOT EXISTS (SELECT 1 FROM ranking_excluded_track e WHERE e.track_id = pt.track_id)
            ), top_tracks AS MATERIALIZED (
                SELECT track_id, COUNT(*) AS pin_count, COUNT(DISTINCT place_id) AS place_count,
                       MAX(created_at) AS latest_pin_created_at
                FROM active_pins
                GROUP BY track_id
                ORDER BY pin_count DESC, place_count DESC, latest_pin_created_at DESC, track_id ASC
                LIMIT 9
            ), top_pins AS MATERIALIZED (
                SELECT p.* FROM active_pins p JOIN top_tracks t ON t.track_id = p.track_id
            ), region_counts AS (
                SELECT track_id, administrative_region_code,
                       MIN(eup_myeon_dong) AS region_name,
                       COUNT(*) AS pin_count, COUNT(DISTINCT place_id) AS place_count,
                       MAX(created_at) AS latest_pin_created_at
                FROM top_pins
                WHERE administrative_region_code IS NOT NULL AND eup_myeon_dong IS NOT NULL
                GROUP BY track_id, administrative_region_code
            ), representative_regions AS MATERIALIZED (
                SELECT DISTINCT ON (track_id) track_id, administrative_region_code, region_name, place_count
                FROM region_counts
                ORDER BY track_id, pin_count DESC, place_count DESC,
                         latest_pin_created_at DESC, administrative_region_code ASC
            ), representative_pins AS MATERIALIZED (
                SELECT DISTINCT ON (track_id) track_id, clip_start_ms
                FROM top_pins
                ORDER BY track_id, like_count DESC, created_at DESC, id DESC
            )
            SELECT t.track_id, t.pin_count, t.place_count,
                   r.administrative_region_code, r.region_name,
                   CASE WHEN r.track_id IS NULL THEN 0 ELSE t.place_count - r.place_count END,
                   p.clip_start_ms
            FROM top_tracks t
            LEFT JOIN representative_regions r ON r.track_id = t.track_id
            JOIN representative_pins p ON p.track_id = t.track_id
            ORDER BY t.pin_count DESC, t.place_count DESC, t.latest_pin_created_at DESC, t.track_id ASC
            """;

    private final EntityManager entityManager;

    @Override
    @SuppressWarnings("unchecked")
    public List<WeeklyTrackRankingAggregate> aggregate(WeeklyTrackRankingPeriod period) {
        List<Object[]> rows = entityManager.createNativeQuery(AGGREGATE_SQL)
                .setParameter("startInclusive", period.startInclusive())
                .setParameter("endExclusive", period.endExclusive())
                .getResultList();
        return rows.stream().map(row -> new WeeklyTrackRankingAggregate(
                ((Number) row[0]).longValue(), ((Number) row[1]).longValue(),
                ((Number) row[2]).longValue(), (String) row[3], (String) row[4],
                ((Number) row[5]).longValue(), ((Number) row[6]).intValue())).toList();
    }
}
