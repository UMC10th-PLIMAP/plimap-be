package com.example.plimap.domain.track.dto;

// iTunes 장르별 매핑 상태와 곡 수. mapped가 false면 아직 매핑을 정하지 않은 장르다.
public record GenreMappingSummary(String itunesGenre, boolean mapped, Long genreId, long trackCount) {
}
