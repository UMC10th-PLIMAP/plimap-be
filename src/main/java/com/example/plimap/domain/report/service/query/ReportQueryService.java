package com.example.plimap.domain.report.service.query;

import com.example.plimap.domain.report.dto.MemberReportReason;
import com.example.plimap.domain.report.dto.ReportReason;
import java.util.List;
import java.util.Map;

public interface ReportQueryService {

    Map<Long, List<ReportReason>> findReasonsByPinIds(List<Long> pinIds);

    Map<Long, List<MemberReportReason>> findReasonsByMemberIds(List<Long> memberIds);

    ReportReason getReasonById(Long reportId);

    boolean existsMemberReport(Long reporterId, Long reportedMemberId);
}
