package com.example.plimap.domain.place.repository.query.impl;

import com.example.plimap.domain.place.dto.HotPlaceCandidate;
import com.example.plimap.domain.place.enums.HotPlaceSort;
import com.example.plimap.domain.place.repository.query.HotPlaceQueryRepository;
import com.example.plimap.global.visibility.Visibility;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class HotPlaceQueryRepositoryImpl implements HotPlaceQueryRepository {

    private static final int RESULT_LIMIT = 12;
    private static final String BASE_QUERY = """
            WITH visible_pin_counts AS MATERIALIZED (
                SELECT p.place_id, COUNT(*) AS pin_count, MAX(p.created_at) AS latest_pin_at
                FROM pin p
                JOIN place_track pt ON pt.id = p.place_track_id
                WHERE p.deleted_at IS NULL AND pt.deleted_at IS NULL
            """ + Visibility.pinVisibleSql("p", "memberId") + """
                GROUP BY p.place_id
            )
            SELECT pl.id, pl.name,
                   ST_Distance(pl.location,
                       ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography) AS distance_meters,
                   pc.pin_count, pc.latest_pin_at
            FROM place pl
            JOIN visible_pin_counts pc ON pc.place_id = pl.id
            WHERE pl.deleted_at IS NULL
            """;
    private static final String REGIONAL_QUERY = """
            SELECT pl.id, pl.name,
                   ST_Distance(pl.location,
                       ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography) AS distance_meters,
                   pc.pin_count, pc.latest_pin_at
            FROM place pl
            JOIN LATERAL (
                SELECT COUNT(*) AS pin_count, MAX(p.created_at) AS latest_pin_at
                FROM pin p
                JOIN place_track pt ON pt.id = p.place_track_id
                WHERE p.place_id = pl.id
                  AND p.deleted_at IS NULL AND pt.deleted_at IS NULL
            """ + Visibility.pinVisibleSql("p", "memberId") + """
            ) pc ON pc.pin_count > 0
            WHERE pl.deleted_at IS NULL
            """;
    private static final String POPULAR_ORDER = """
            ORDER BY pc.pin_count DESC, distance_meters ASC, pl.id ASC
            LIMIT :resultLimit
            """;
    private static final String LATEST_ORDER = """
            ORDER BY pc.latest_pin_at DESC, distance_meters ASC, pl.id ASC
            LIMIT :resultLimit
            """;

    private final EntityManager entityManager;

    @Override
    public List<HotPlaceCandidate> findRegion3(Long memberId, String code, double latitude,
                                                double longitude, HotPlaceSort sort) {
        return query("AND pl.administrative_region_code = :code", memberId, latitude,
                longitude, sort, Map.of("code", code), REGIONAL_QUERY);
    }

    @Override
    public List<HotPlaceCandidate> findRegion2(Long memberId, String sido, String sigungu,
                                                double latitude, double longitude,
                                                HotPlaceSort sort) {
        return query("AND pl.sido = :sido AND pl.sigungu = :sigungu", memberId, latitude,
                longitude, sort, Map.of("sido", sido, "sigungu", sigungu), REGIONAL_QUERY);
    }

    @Override
    public List<HotPlaceCandidate> findRegion1(Long memberId, String sido, double latitude,
                                                double longitude, HotPlaceSort sort) {
        return query("AND pl.sido = :sido", memberId, latitude, longitude, sort,
                Map.of("sido", sido), REGIONAL_QUERY);
    }

    @Override
    public List<HotPlaceCandidate> findGlobal(Long memberId, double latitude, double longitude,
                                               HotPlaceSort sort) {
        return query("", memberId, latitude, longitude, sort, Map.of(), BASE_QUERY);
    }

    @SuppressWarnings("unchecked")
    private List<HotPlaceCandidate> query(String regionCondition, Long memberId,
                                           double latitude, double longitude, HotPlaceSort sort,
                                           Map<String, Object> parameters, String baseQuery) {
        String order = sort == HotPlaceSort.POPULAR ? POPULAR_ORDER : LATEST_ORDER;
        var query = entityManager.createNativeQuery(baseQuery + regionCondition + "\n" + order)
                .setParameter("memberId", memberId)
                .setParameter("latitude", latitude)
                .setParameter("longitude", longitude)
                .setParameter("resultLimit", RESULT_LIMIT);
        parameters.forEach(query::setParameter);
        List<Object[]> rows = query.getResultList();
        return rows.stream()
                .map(row -> new HotPlaceCandidate(
                        ((Number) row[0]).longValue(),
                        (String) row[1],
                        ((Number) row[2]).doubleValue(),
                        ((Number) row[3]).longValue(),
                        toInstant(row[4])
                ))
                .toList();
    }

    private Instant toInstant(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof OffsetDateTime dateTime) {
            return dateTime.toInstant();
        }
        return (Instant) value;
    }
}
