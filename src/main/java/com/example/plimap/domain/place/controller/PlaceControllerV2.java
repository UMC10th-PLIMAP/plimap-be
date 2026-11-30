package com.example.plimap.domain.place.controller;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.place.controller.docs.PlaceControllerDocsV2;
import com.example.plimap.domain.place.dto.response.HotPlaceResponse;
import com.example.plimap.domain.place.enums.HotPlaceSort;
import com.example.plimap.domain.place.exception.PlaceSuccessCode;
import com.example.plimap.domain.place.service.query.impl.HotPlaceQueryService;
import com.example.plimap.global.apiPayload.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/places")
@RequiredArgsConstructor
@Validated
public class PlaceControllerV2 implements PlaceControllerDocsV2 {

    private final HotPlaceQueryService hotPlaceQueryService;

    @Override
    @GetMapping("/popular")
    public ResponseEntity<ApiResponse<HotPlaceResponse.ListResult>> getHotPlaces(
            @AuthenticationPrincipal AuthMember currentMember,
            @RequestParam(defaultValue = "popular") String sort,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude
    ) {
        HotPlaceResponse.ListResult result = hotPlaceQueryService.getHotPlaces(
                currentMember.getMember().getId(), HotPlaceSort.fromQuery(sort),
                latitude, longitude);
        return ResponseEntity.status(PlaceSuccessCode.PLACE_HOT_LIST_SUCCESS.getStatus())
                .body(ApiResponse.success(PlaceSuccessCode.PLACE_HOT_LIST_SUCCESS, result));
    }
}
