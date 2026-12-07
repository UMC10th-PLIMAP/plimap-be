package com.example.plimap.domain.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

// 플리맵 장르(프로필 장르 선택지)
@Schema(name = "GenreOptionResponse")
public record GenreOption(
        @Schema(description = "장르 ID", example = "1") Long genreId,
        @Schema(description = "장르 이름", example = "K-POP") String name
) {
}
