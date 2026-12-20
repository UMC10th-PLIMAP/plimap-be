package com.example.plimap.domain.track.repository.impl;

import com.example.plimap.domain.track.dto.GenreMappingSummary;
import com.example.plimap.domain.track.repository.GenreMappingRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

// genre_mapping은 조회·덮어쓰기만 하는 작은 표라 엔티티 없이 네이티브 쿼리로 다룬다.
@Repository
@RequiredArgsConstructor
public class GenreMappingRepositoryImpl implements GenreMappingRepository {

    private static final String SUMMARY_SQL = """
            WITH genres AS (
                SELECT itunes_genre FROM track WHERE itunes_genre IS NOT NULL
                UNION
                SELECT itunes_genre FROM genre_mapping
            )
            SELECT g.itunes_genre, m.itunes_genre IS NOT NULL, m.genre_id,
                   (SELECT count(*) FROM track t WHERE t.itunes_genre = g.itunes_genre) AS track_count
            FROM genres g
            LEFT JOIN genre_mapping m ON m.itunes_genre = g.itunes_genre
            ORDER BY track_count DESC, g.itunes_genre ASC
            """;

    private final EntityManager entityManager;

    @Override
    public void upsert(String itunesGenre, Long genreId, Long adminId, Instant updatedAt) {
        entityManager.createNativeQuery("""
                        INSERT INTO genre_mapping(itunes_genre, genre_id, updated_by, updated_at)
                        VALUES (:itunesGenre, :genreId, :adminId, :updatedAt)
                        ON CONFLICT (itunes_genre) DO UPDATE
                        SET genre_id = EXCLUDED.genre_id, updated_by = EXCLUDED.updated_by,
                            updated_at = EXCLUDED.updated_at
                        """)
                .setParameter("itunesGenre", itunesGenre)
                .setParameter("genreId", genreId)
                .setParameter("adminId", adminId)
                .setParameter("updatedAt", updatedAt)
                .executeUpdate();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Optional<Long> findMappedGenreId(String itunesGenre) {
        if (itunesGenre == null) {
            return Optional.empty();
        }
        List<Number> rows = entityManager.createNativeQuery(
                        "SELECT genre_id FROM genre_mapping WHERE itunes_genre = :itunesGenre AND genre_id IS NOT NULL")
                .setParameter("itunesGenre", itunesGenre)
                .getResultList();
        return rows.stream().findFirst().map(Number::longValue);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<GenreMappingSummary> findSummaries() {
        List<Object[]> rows = entityManager.createNativeQuery(SUMMARY_SQL).getResultList();
        return rows.stream().map(row -> new GenreMappingSummary(
                (String) row[0], (Boolean) row[1], row[2] == null ? null : ((Number) row[2]).longValue(),
                ((Number) row[3]).longValue())).toList();
    }
}
