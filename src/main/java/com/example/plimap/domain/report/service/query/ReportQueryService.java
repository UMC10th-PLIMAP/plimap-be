package com.example.plimap.domain.report.service.query;

import com.example.plimap.domain.report.dto.MemberReportReason;
import com.example.plimap.domain.report.dto.ReceivedReportSummary;
import com.example.plimap.domain.report.dto.ReportReason;
import java.util.List;
import java.util.Map;

public interface ReportQueryService {

    Map<Long, List<ReportReason>> findReasonsByPinIds(List<Long> pinIds);

    Map<Long, List<MemberReportReason>> findReasonsByMemberIds(List<Long> memberIds);

    ReportReason getReasonById(Long reportId);

    boolean existsMemberReport(Long reporterId, Long reportedMemberId);

    // 회원 본인(프로필)과 회원이 쓴 핀이 받은 신고 수
    ReceivedReportSummary summarizeReceivedReports(Long memberId);

    // 핀 벌점으로 핀과 함께 삭제될 신고 수(ADM-05 처리 완료 집계)
    long countPinReports(Long pinId);
}
