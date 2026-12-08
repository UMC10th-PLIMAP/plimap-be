package com.example.plimap.domain.report.service.query.impl;

import com.example.plimap.domain.report.dto.MemberReportReason;
import com.example.plimap.domain.report.dto.ReceivedReportSummary;
import com.example.plimap.domain.report.dto.ReportReason;
import com.example.plimap.domain.report.exception.ReportErrorCode;
import com.example.plimap.domain.report.exception.ReportException;
import com.example.plimap.domain.report.repository.ReportRepository;
import com.example.plimap.domain.report.service.query.ReportQueryService;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportQueryServiceImpl implements ReportQueryService {

    private final ReportRepository reportRepository;

    @Override
    public Map<Long, List<ReportReason>> findReasonsByPinIds(List<Long> pinIds) {
        if (pinIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return reportRepository.findReasonsByReportedPinIds(pinIds).stream()
                .collect(Collectors.groupingBy(ReportReason::pinId));
    }

    @Override
    public Map<Long, List<MemberReportReason>> findReasonsByMemberIds(List<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return reportRepository.findReasonsByReportedMemberIds(memberIds).stream()
                .collect(Collectors.groupingBy(MemberReportReason::memberId));
    }

    @Override
    public boolean existsMemberReport(Long reporterId, Long reportedMemberId) {
        return reportRepository.existsByReporter_IdAndReportedMember_Id(reporterId, reportedMemberId);
    }

    @Override
    public ReportReason getReasonById(Long reportId) {
        return reportRepository.findReasonById(reportId)
                .orElseThrow(() -> new ReportException(ReportErrorCode.REPORT_NOT_FOUND));
    }

    @Override
    public ReceivedReportSummary summarizeReceivedReports(Long memberId) {
        return new ReceivedReportSummary(
                reportRepository.countByReportedPin_Member_IdAndReviewed(memberId, false),
                reportRepository.countByReportedPin_Member_IdAndReviewed(memberId, true),
                reportRepository.countByReportedMember_IdAndReviewed(memberId, false),
                reportRepository.countByReportedMember_IdAndReviewed(memberId, true));
    }

    @Override
    public long countPinReports(Long pinId) {
        return reportRepository.countByReportedPin_Id(pinId);
    }
}
