package com.example.plimap.domain.report.dto;

import com.example.plimap.domain.report.enums.ReportCategory;
import java.time.Instant;

public record MemberReportReason(
        Long reportId,
        Long memberId,
        ReportCategory category,
        String detail,
        String reporterNickname,
        Instant createdAt
) {}
