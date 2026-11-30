package com.example.plimap.domain.member.controller;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.member.controller.docs.MemberControllerDocsV2;
import com.example.plimap.domain.member.dto.Pagination;
import com.example.plimap.domain.member.dto.response.MemberResponse;
import com.example.plimap.domain.member.exception.MemberSuccessCode;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.global.apiPayload.ApiResponse;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/members")
@RequiredArgsConstructor
public class MemberControllerV2 implements MemberControllerDocsV2 {

    private final MemberCommandService memberCommandService;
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

    @Override
    @PostMapping("/{memberId}/block")
    public ApiResponse<Void> block(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long memberId
    ) {
        memberCommandService.block(authMember.getMember().getId(), memberId);
        return ApiResponse.success(MemberSuccessCode.BLOCKED, null);
    }

    @Override
    @DeleteMapping("/{memberId}/block")
    public ApiResponse<Void> unblock(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long memberId
    ) {
        memberCommandService.unblock(authMember.getMember().getId(), memberId);
        return ApiResponse.success(MemberSuccessCode.UNBLOCKED, null);
    }

    @Override
    @GetMapping("/me/blocks")
    public ApiResponse<List<MemberResponse.BlockedItem>> getBlockedMembers(
            @AuthenticationPrincipal AuthMember authMember
    ) {
        List<MemberResponse.BlockedItem> response =
                memberQueryService.findBlockedMembers(authMember.getMember().getId());
        return ApiResponse.success(MemberSuccessCode.BLOCKS_FETCHED, response);
    }
}
