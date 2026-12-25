package com.example.plimap.domain.home.controller;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.home.controller.docs.MagazineControllerDocs;
import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.domain.home.exception.HomeSuccessCode;
import com.example.plimap.domain.home.service.command.MagazineCommandService;
import com.example.plimap.domain.home.service.query.MagazineQueryService;
import com.example.plimap.global.apiPayload.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/home")
@RequiredArgsConstructor
public class MagazineController implements MagazineControllerDocs {

    private final MagazineQueryService magazineQueryService;
    private final MagazineCommandService magazineCommandService;

    @Override
    @GetMapping("/magazine")
    public ResponseEntity<ApiResponse<HomeResponse.Magazine>> getMagazine(
            @AuthenticationPrincipal AuthMember currentMember,
            @RequestParam(required = false) Long excludeCurationId) {
        magazineCommandService.confirmTodayStory();
        return ResponseEntity.status(HomeSuccessCode.MAGAZINE_FETCHED.getStatus())
                .body(ApiResponse.success(HomeSuccessCode.MAGAZINE_FETCHED,
                        magazineQueryService.getHomeMagazine(excludeCurationId)));
    }

    @Override
    @GetMapping("/magazine/{curationId}")
    public ResponseEntity<ApiResponse<MagazineDetail>> getMagazineDetail(
            @AuthenticationPrincipal AuthMember currentMember,
            @PathVariable Long curationId) {
        return ResponseEntity.status(HomeSuccessCode.MAGAZINE_DETAIL_FETCHED.getStatus())
                .body(ApiResponse.success(HomeSuccessCode.MAGAZINE_DETAIL_FETCHED,
                        magazineQueryService.getHomeMagazineDetail(curationId)));
    }
}
