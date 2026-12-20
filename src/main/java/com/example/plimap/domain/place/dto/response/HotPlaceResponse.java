package com.example.plimap.domain.place.dto.response;

import com.example.plimap.domain.place.enums.PopularPlaceScopeLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

public final class HotPlaceResponse {

    private HotPlaceResponse() {
    }

    @Schema(name = "HotPlaceListResponseV2")
    public record ListResult(
            @Schema(description = "실제 조회 범위", allowableValues = {"REGION3", "REGION2", "REGION1", "GLOBAL"})
            PopularPlaceScopeLevel scopeLevel,
            @Schema(description = "실제 조회 범위명", example = "강남구")
            String scopeName,
            List<Item> places
    ) {
        public ListResult {
            places = List.copyOf(places);
        }
    }

    @Schema(name = "HotPlaceItemV2")
    public record Item(
            Long placeId,
            String placeName,
            @Schema(nullable = true) String albumImageUrl,
            @Schema(nullable = true) String representativeComment,
            long activePinCount,
            @Schema(description = "현재 위치에서 장소까지의 거리(미터)", example = "1200") long distanceMeters,
            Instant latestPinAt
    ) {
    }
}
