package com.example.plimap.domain.home.controller;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.home.controller.docs.WeeklyTrackRankingControllerDocs;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.domain.home.exception.HomeSuccessCode;
import com.example.plimap.domain.home.service.query.WeeklyTrackRankingQueryService;
import com.example.plimap.global.apiPayload.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/home")
@RequiredArgsConstructor
public class WeeklyTrackRankingController implements WeeklyTrackRankingControllerDocs {
    private final WeeklyTrackRankingQueryService queryService;

    @Override
    @GetMapping("/weekly-top-tracks")
    public ResponseEntity<ApiResponse<HomeResponse.WeeklyTopTracks>> getWeeklyTopTracks(
            @AuthenticationPrincipal AuthMember currentMember) {
        return ResponseEntity.status(HomeSuccessCode.WEEKLY_TOP_TRACKS.getStatus())
                .body(ApiResponse.success(HomeSuccessCode.WEEKLY_TOP_TRACKS, queryService.getWeeklyTopTracks()));
    }
}
