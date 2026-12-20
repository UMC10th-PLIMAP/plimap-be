package com.example.plimap.domain.report.dto;

// 회원이 받은 신고 수(ADM-05 상세). 처리 전은 reviewed = false, 처리 완료는 reviewed = true다.
public record ReceivedReportSummary(
        long pinPending,
        long pinResolved,
        long profilePending,
        long profileResolved
) {
}
