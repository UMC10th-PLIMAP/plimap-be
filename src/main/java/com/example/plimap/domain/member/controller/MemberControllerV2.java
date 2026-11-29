package com.example.plimap.domain.member.controller;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.member.controller.docs.MemberControllerDocsV2;
import com.example.plimap.domain.member.dto.Pagination;
import com.example.plimap.domain.member.dto.response.MemberResponse;
import com.example.plimap.domain.member.exception.MemberSuccessCode;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.global.apiPayload.ApiResponse;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/members")
@RequiredArgsConstructor
public class MemberControllerV2 implements MemberControllerDocsV2 {

    private final MemberQueryService memberQueryService;

    @GetMapping("/recommend")
    public ApiResponse<Pagination<MemberResponse.MemberRecommend>> getRecommendMembers(
            @AuthenticationPrincipal AuthMember authMember,
            @Min(1) @RequestParam(required = false, defaultValue = "2") Integer pageSize,
            @RequestParam(required = false) String cursor
    ) {
        Pagination<MemberResponse.MemberRecommend> result = memberQueryService.getRecommendMembers(authMember.getMember().getId(), cursor, pageSize);
        return ApiResponse.success(MemberSuccessCode.RECOMMEND_MEMBERS, result);
    }

}
