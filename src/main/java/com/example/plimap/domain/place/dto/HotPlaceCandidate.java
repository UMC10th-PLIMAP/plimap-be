package com.example.plimap.domain.place.dto;

import java.time.Instant;

public record HotPlaceCandidate(
        Long placeId,
        String placeName,
        double distanceMeters,
        long activePinCount,
        Instant latestPinAt
) {
}
