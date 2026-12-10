package com.example.plimap.domain.track.repository;

import com.example.plimap.domain.track.dto.GenreMappingSummary;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface GenreMappingRepository {

    // 매핑을 저장한다. 이미 있으면 덮어쓴다. genreId null은 '매핑 안 함'이다.
    void upsert(String itunesGenre, Long genreId, Long adminId, Instant updatedAt);

    // 매핑된 플리맵 장르 ID. 매핑이 없거나 '매핑 안 함'이면 empty.
    Optional<Long> findMappedGenreId(String itunesGenre);

    // 곡에 있거나 매핑이 있는 iTunes 장르 전체(곡 수 많은 순)
    List<GenreMappingSummary> findSummaries();
}
