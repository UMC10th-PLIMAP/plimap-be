package com.example.plimap.domain.admin.service.command.impl;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.exception.AdminErrorCode;
import com.example.plimap.domain.admin.exception.AdminException;
import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.auth.service.query.AuthQueryService;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.member.service.command.MemberWithdrawalCommandService;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.service.command.PinCommandService;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.report.dto.ReportReason;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.domain.report.exception.ReportErrorCode;
import com.example.plimap.domain.report.exception.ReportException;
import com.example.plimap.domain.report.service.command.ReportCommandService;
import com.example.plimap.domain.report.service.query.ReportQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * report/pin/member/notification/track 도메인 Service만 조합하는 최상위 오케스트레이터.
 * report 도메인이 이미 member/pin 도메인을 참조하고 있어, 캐스케이드 삭제 로직을 member나 pin
 * 도메인 안에 두면 순환 빈 의존이 생긴다 — 아무도 의존하지 않는 admin 도메인에 둬서 회피한다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AdminCommandServiceImpl implements AdminCommandService {

    private final PinQueryService pinQueryService;
    private final PinCommandService pinCommandService;
    private final MemberQueryService memberQueryService;
    private final MemberCommandService memberCommandService;
    private final MemberWithdrawalCommandService memberWithdrawalCommandService;
    private final ReportCommandService reportCommandService;
    private final ReportQueryService reportQueryService;
    private final AuthQueryService authQueryService;

    @Override
    public void reviewPinReport(Long pinId, boolean grantPenalty) {
        if (grantPenalty) {
            // 벌점 부여는 사유(어떤 신고를 근거로 삼는지)·기간을 admin이 직접 고르는
            // grantPinSanction()으로 이전됐다. 이 API는 반려 전용으로만 남는다.
            throw new AdminException(AdminErrorCode.PENALTY_GRANT_NOT_SUPPORTED);
        }
        pinCommandService.resetPinReportCount(pinId);
        reportCommandService.markPinReportsReviewed(pinId);
    }

    @Override
    public void reviewProfileReport(Long memberId, boolean grantPenalty) {
        if (grantPenalty) {
            // 벌점 부여는 admin이 사유(category/detail)·기간을 직접 작성하는
            // grantMemberSanction()으로 이전됐다. 이 API는 반려 전용으로만 남는다.
            throw new AdminException(AdminErrorCode.PENALTY_GRANT_NOT_SUPPORTED);
        }
        memberCommandService.resetReportCount(memberId);
        // 신고 누적만 0으로 되돌리고 신고 기록은 남겨 같은 신고자의 재신고를 막는다.
        reportCommandService.markMemberReportsReviewed(memberId);
    }

    @Override
    public void grantPinSanction(Long pinId, Long reportId, SuspensionPeriod period) {
        ReportReason reason = reportQueryService.getReasonById(reportId);
        if (!pinId.equals(reason.pinId())) {
            throw new ReportException(ReportErrorCode.REPORT_PIN_MISMATCH);
        }

        Pin pin = pinQueryService.getActivePin(pinId);
        Long ownerId = pin.getMember().getId();
        // 핀 삭제와 함께 그 핀의 신고도 삭제된다(정책 1-5). 처리 완료 표시는 필요 없다.
        pinCommandService.penalizePin(pinId);

        if (memberCommandService.applySanction(ownerId, period, reason.category(), reason.detail())) {
            memberWithdrawalCommandService.withdrawByPenalty(ownerId);
        }
    }

    @Override
    public void grantMemberSanction(Long memberId, SuspensionPeriod period, ReportCategory reasonCategory, String reasonDetail) {
        String newNickname = memberQueryService.pickAvailablePenaltyNickname();
        memberCommandService.replacePenalizedNickname(memberId, newNickname);
        // replacePenalizedNickname이 신고 누적을 0으로 초기화하므로 그 신고들은 처리 완료로 표시한다.
        reportCommandService.markMemberReportsReviewed(memberId);

        if (memberCommandService.applySanction(memberId, period, reasonCategory, reasonDetail)) {
            memberWithdrawalCommandService.withdrawByPenalty(memberId);
        }
    }

    @Override
    public AdminResponse.MemberDetail regenerateMemberNickname(Long memberId) {
        String newNickname = memberQueryService.pickAvailablePenaltyNickname();
        memberCommandService.regenerateNickname(memberId, newNickname);

        Member updated = memberQueryService.getMemberById(memberId);
        String email = authQueryService.findEmailByMemberId(memberId).orElse(null);
        return AdminResponse.MemberDetail.from(updated, email);
    }
}
