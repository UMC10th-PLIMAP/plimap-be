package com.example.plimap.domain.home.dto;

/** DB 집계 결과. API 응답 DTO가 아니다. */
public record WeeklyTrackRankingAggregate(
        Long trackId,
        long pinCount,
        long placeCount,
        String representativeRegionCode,
        String representativeRegion,
        long otherPlaceCount,
        int clipStartMs) {
}
