package com.example.plimap.domain.member.repository.query;

import java.time.Instant;
import java.util.List;

public record MemberRecommendRow(
        Long id,
        String nickname,
        String profileImageObjectKey,
        Instant createdAt,
        Long matchedGenreCount,
        String representativeSongTitle,
        String representativeSongSinger,
        Boolean isFollowing
) {
}