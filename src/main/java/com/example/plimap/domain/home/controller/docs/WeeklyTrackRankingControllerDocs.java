package com.example.plimap.domain.home.controller.docs;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.global.apiPayload.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@Tag(name = "Home", description = "홈 화면 API")
public interface WeeklyTrackRankingControllerDocs {
    @Operation(summary = "이번 주 많이 꽂힌 곡 조회", description = "로그인 사용자에게 가장 최근 성공한 기준일(baseDate)의 주간 랭킹을 반환합니다. "
            + "위치는 필요하지 않으며 clipStartMs는 밀리초입니다. 스냅샷이 없으면 baseDate=null, tracks=[]이고, "
            + "최신 스냅샷의 집계가 0건이면 해당 baseDate와 tracks=[]를 반환합니다. 배치 실패 시에도 가장 최근 성공 스냅샷을 사용합니다.")
    @ApiResponses({@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "HOME_WEEKLY_TOP_TRACKS_SUCCESS"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 필요")})
    ResponseEntity<ApiResponse<HomeResponse.WeeklyTopTracks>> getWeeklyTopTracks(
            @AuthenticationPrincipal @Parameter(hidden = true) AuthMember currentMember);
}
