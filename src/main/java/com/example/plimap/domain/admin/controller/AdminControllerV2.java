package com.example.plimap.domain.admin.controller;

import com.example.plimap.domain.admin.controller.docs.AdminControllerDocsV2;
import com.example.plimap.domain.admin.dto.request.AdminReqDTO;
import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.exception.AdminSuccessCode;
import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.admin.service.query.AdminQueryService;
import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import com.example.plimap.global.apiPayload.ApiResponse;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v2/admin")
@RequiredArgsConstructor
public class AdminControllerV2 implements AdminControllerDocsV2 {

    private final AdminQueryService adminQueryService;
    private final AdminCommandService adminCommandService;

    @Override
    @PostMapping("/pins/{pinId}/penalty")
    public ApiResponse<AdminResponse.PinReportResult> processPinReport(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long pinId,
            @RequestBody @Valid AdminReqDTO.ReportDecision request
    ) {
        return ApiResponse.success(
                AdminSuccessCode.PIN_REPORT_PROCESSED,
                adminCommandService.processPinReport(authMember.getMember().getId(), pinId,
                        request.grantPenalty(), request.category(), request.detail(), request.memo())
        );
    }

    @Override
    @PostMapping("/members/{memberId}/penalty")
    public ApiResponse<AdminResponse.ProfileReportResult> processProfileReport(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long memberId,
            @RequestBody @Valid AdminReqDTO.ReportDecision request
    ) {
        return ApiResponse.success(
                AdminSuccessCode.PROFILE_REPORT_PROCESSED,
                adminCommandService.processProfileReport(authMember.getMember().getId(), memberId,
                        request.grantPenalty(), request.category(), request.detail(), request.memo())
        );
    }

    @Override
    @GetMapping("/members/reports")
    public ApiResponse<AdminResponse.ReportedMemberPage> getReportedMembers(
            @RequestParam(defaultValue = "ALL") PinReportFilter filter,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize
    ) {
        return ApiResponse.success(
                AdminSuccessCode.REPORTED_MEMBERS_FETCHED,
                adminQueryService.getReportedMembers(filter, page, pageSize)
        );
    }

    @Override
    @GetMapping("/members")
    public ApiResponse<AdminResponse.MemberListPage> searchMembers(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) MemberStatus status,
            @RequestParam(required = false) AuthProvider provider,
            @RequestParam(defaultValue = "false") boolean includeInternal,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize
    ) {
        return ApiResponse.success(
                AdminSuccessCode.MEMBERS_FETCHED,
                adminQueryService.searchMembers(query, status, provider, includeInternal, page, pageSize)
        );
    }

    @Override
    @PatchMapping("/members/{memberId}/internal")
    public ApiResponse<AdminResponse.MemberInternal> changeMemberInternal(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long memberId,
            @RequestBody @Valid AdminReqDTO.ChangeInternal request
    ) {
        return ApiResponse.success(
                AdminSuccessCode.MEMBER_INTERNAL_CHANGED,
                adminCommandService.changeMemberInternal(authMember.getMember().getId(), memberId, request.isInternal())
        );
    }

    @Override
    @GetMapping("/members/{memberId}")
    public ApiResponse<AdminResponse.MemberDetailV2> getMemberDetail(@PathVariable Long memberId) {
        return ApiResponse.success(
                AdminSuccessCode.MEMBER_DETAIL_FETCHED,
                adminQueryService.getMemberDetailV2(memberId)
        );
    }

    @Override
    @GetMapping("/members/{memberId}/email")
    public ApiResponse<AdminResponse.MemberEmail> getMemberEmail(
            @AuthenticationPrincipal AuthMember authMember,
            @PathVariable Long memberId
    ) {
        return ApiResponse.success(
                AdminSuccessCode.MEMBER_EMAIL_FETCHED,
                adminCommandService.viewMemberEmail(authMember.getMember().getId(), memberId)
        );
    }
}
