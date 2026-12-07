package com.example.plimap.domain.admin.service.command;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.report.enums.ReportCategory;

public interface AdminCommandService {

    void reviewPinReport(Long adminId, Long pinId, boolean grantPenalty);

    void reviewProfileReport(Long adminId, Long memberId, boolean grantPenalty);

    void grantPinSanction(Long adminId, Long pinId, Long reportId, SuspensionPeriod period);

    void grantMemberSanction(Long adminId, Long memberId, SuspensionPeriod period, ReportCategory reasonCategory, String reasonDetail);

    // 문제없음이면 null, 벌점이면 처리 후 작성자 상태를 반환한다(ADM-03).
    AdminResponse.PinReportResult processPinReport(Long adminId, Long pinId, boolean grantPenalty,
                                                   ReportCategory category, String detail, String memo);

    // 문제없음이면 null, 벌점이면 새 닉네임과 처리 후 상태를 반환한다(ADM-04).
    AdminResponse.ProfileReportResult processProfileReport(Long adminId, Long memberId, boolean grantPenalty,
                                                           ReportCategory category, String detail, String memo);

    AdminResponse.MemberDetail regenerateMemberNickname(Long adminId, Long memberId);
}
