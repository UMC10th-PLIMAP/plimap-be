package com.example.plimap.domain.place.controller.docs;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.place.dto.request.PlaceRequest;
import com.example.plimap.domain.place.dto.response.HotPlaceResponse;
import com.example.plimap.global.apiPayload.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@Tag(name = "Place", description = "장소 API")
public interface PlaceControllerDocsV2 {

    @Operation(
            summary = "내 주변 HOT한 장소 조회 (HM-04)",
            description = "sort=popular(기본)은 조회 가능한 활성 PIN 수 DESC, 거리 ASC, placeId ASC, "
                    + "sort=latest는 가장 최근 조회 가능한 활성 PIN 등록 시각 DESC, 거리 ASC, placeId ASC로 "
                    + "정렬합니다. 읍면동, 시군구, 시도에서 각각 장소가 12개 미만이면 이전 결과를 "
                    + "누적하지 않고 상위 지역을 다시 조회하며 전국 결과는 12개 미만이어도 반환합니다. "
                    + "대표 PIN은 좋아요 수 DESC, 등록 시각 DESC 순으로 선정합니다. "
                    + "신고 누적 및 차단 정책은 집계와 대표 PIN에 동일하게 적용됩니다. "
                    + "장소별로 placeId, placeName, albumImageUrl, representativeComment만 반환합니다. "
                    + "(관련 화면: HM-04)"
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200", description = "조회 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "sort 또는 위치 검증 실패",
                    content = @Content(schema = @Schema(implementation =
                            com.example.plimap.global.swagger.ErrorApiResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "인증 실패"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "502", description = "행정구역 변환 API 실패"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "504", description = "행정구역 변환 API 시간 초과")
    })
    ResponseEntity<ApiResponse<HotPlaceResponse.ListResult>> getHotPlaces(
            @AuthenticationPrincipal AuthMember currentMember,
            @Parameter(description = "정렬 방식", example = "popular",
                    schema = @Schema(allowableValues = {"popular", "latest"}, defaultValue = "popular"))
            @Pattern(regexp = "popular|latest", message = "정렬 방식이 올바르지 않습니다.")
            String sort,
            @Parameter(description = "사용자 현재 위도", required = true, example = "37.5283")
            @NotNull(message = PlaceRequest.INVALID_LOCATION_MESSAGE)
            @DecimalMin(value = "-90", message = PlaceRequest.INVALID_LOCATION_MESSAGE)
            @DecimalMax(value = "90", message = PlaceRequest.INVALID_LOCATION_MESSAGE)
            Double latitude,
            @Parameter(description = "사용자 현재 경도", required = true, example = "126.9326")
            @NotNull(message = PlaceRequest.INVALID_LOCATION_MESSAGE)
            @DecimalMin(value = "-180", message = PlaceRequest.INVALID_LOCATION_MESSAGE)
            @DecimalMax(value = "180", message = PlaceRequest.INVALID_LOCATION_MESSAGE)
            Double longitude
    );
}
