package com.example.plimap.domain.member.dto;

import java.time.Instant;

public record RecommendCursorInfo(
        Long matchedGenreCount,
        Instant createdAt,
        Long memberId
) {
}
