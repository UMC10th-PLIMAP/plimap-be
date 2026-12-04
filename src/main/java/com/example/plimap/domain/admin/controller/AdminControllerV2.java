package com.example.plimap.domain.admin.controller;

import com.example.plimap.domain.admin.controller.docs.AdminControllerDocsV2;
import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.exception.AdminSuccessCode;
import com.example.plimap.domain.admin.service.query.AdminQueryService;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import com.example.plimap.global.apiPayload.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v2/admin")
@RequiredArgsConstructor
public class AdminControllerV2 implements AdminControllerDocsV2 {

    private final AdminQueryService adminQueryService;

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
}
