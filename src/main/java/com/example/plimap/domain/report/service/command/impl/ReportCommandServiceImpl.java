package com.example.plimap.domain.report.service.command.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.BlockSource;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.event.PinReportsResolvedEvent;
import com.example.plimap.domain.pin.service.command.PinCommandService;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.report.dto.request.ReportRequest;
import com.example.plimap.domain.report.entity.Report;
import com.example.plimap.domain.report.exception.ReportErrorCode;
import com.example.plimap.domain.report.exception.ReportException;
import com.example.plimap.domain.report.repository.ReportRepository;
import com.example.plimap.domain.report.repository.ReportResolutionRepository;
import com.example.plimap.domain.report.service.command.ReportCommandService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ReportCommandServiceImpl implements ReportCommandService {

    private final MemberQueryService memberQueryService;
    private final MemberCommandService memberCommandService;
    private final PinQueryService pinQueryService;
    private final PinCommandService pinCommandService;
    private final ReportRepository reportRepository;
    private final ReportResolutionRepository resolutions;

    @Value("${plimap.notification.service-enabled:false}")
    private boolean serviceNotificationsEnabled;

    @Override
    public void reportMember(Member reporter, Long reportedMemberId, ReportRequest.Create request) {
        // 볼 수 없는 회원(차단·신고 누적 숨김)은 신고도 할 수 없다(정책 4-8). 프로필 조회와 같은 404를 준다.
        Member reportedMember = memberQueryService.getVisibleMember(reportedMemberId, reporter.getId());
        Report report = Report.createMemberReport(
                reporter,
                reportedMember,
                request.category(),
                request.detail()
        );

        if (reportRepository.existsByReporter_IdAndReportedMember_Id(
                reporter.getId(),
                reportedMemberId
        )) {
            throw new ReportException(ReportErrorCode.REPORT_MEMBER_ALREADY_EXISTS);
        }

        // 자동 차단(두 회원 행을 ID 오름차순으로 잠금)을 신고 쓰기보다 먼저 한다. 신고 누적 UPDATE가 대상 행을 먼저 잠그면
        // 잠금 순서가 뒤집혀 동시에 실행되는 팔로우·차단과 교착될 수 있다.
        memberCommandService.blockInternal(reporter.getId(), reportedMemberId, BlockSource.REPORT);
        saveReport(report, ReportErrorCode.REPORT_MEMBER_ALREADY_EXISTS);
        memberCommandService.increaseReportCount(reportedMemberId);
    }

    @Override
    public void reportPin(Member reporter, Long reportedPinId, ReportRequest.Create request) {
        // 보이지 않는 핀(차단·신고 누적 숨김)은 존재 여부(비공개 여부 등)도 드러나지 않도록 다른 검사보다 먼저 404로 막는다.
        Pin reportedPin = pinQueryService.getVisiblePin(reportedPinId, reporter.getId());
        Long pinOwnerId = reportedPin.getMember().getId();
        validatePinReportTarget(reporter, reportedPin);

        Report report = Report.createPinReport(
                reporter,
                reportedPin,
                request.category(),
                request.detail()
        );

        if (reportRepository.existsByReporter_IdAndReportedPin_Id(reporter.getId(), reportedPinId)) {
            throw new ReportException(ReportErrorCode.REPORT_PIN_ALREADY_EXISTS);
        }

        // 핀 하나만 신고해도 작성자 전체를 자동 차단한다(직접 차단과 같은 처리: 팔로우·좋아요 삭제 + 차단 기록).
        // 회원 행 잠금이 다른 쓰기보다 먼저 오도록 신고 저장 전에 수행한다(프로필 신고와 같은 이유).
        memberCommandService.blockInternal(reporter.getId(), pinOwnerId, BlockSource.REPORT);
        saveReport(report, ReportErrorCode.REPORT_PIN_ALREADY_EXISTS);
        pinCommandService.increaseReportCount(reportedPinId);
    }

    private void validatePinReportTarget(Member reporter, Pin reportedPin) {
        if (isSameMember(reporter, reportedPin.getMember())) {
            throw new ReportException(ReportErrorCode.REPORT_OWN_PIN_NOT_ALLOWED);
        }
        if (!reportedPin.isFeedPublic()) {
            throw new ReportException(ReportErrorCode.REPORT_PRIVATE_PIN_NOT_ALLOWED);
        }
    }

    private boolean isSameMember(Member reporter, Member pinAuthor) {
        if (reporter == pinAuthor) {
            return true;
        }
        return reporter.getId() != null && reporter.getId().equals(pinAuthor.getId());
    }

    @Override
    public void deleteReportsByPinIds(List<Long> pinIds) {
        if (pinIds.isEmpty()) {
            return;
        }
        reportRepository.deleteAllByReportedPinIdIn(pinIds);
    }

    @Override
    public void deleteReportsAgainstMember(Long memberId) {
        reportRepository.deleteAllByReportedMemberId(memberId);
    }

    @Override
    public void deleteReportsByReporter(Long memberId) {
        // 삭제될 신고가 대상(핀/회원)의 reportCount에 이미 반영돼 있으므로, row를 지우기 전에
        // 캐시된 카운트를 먼저 보정해야 신고 이력과 자동숨김 기준(reportCount)이 어긋나지 않는다.
        reportRepository.findReportedPinIdsByReporterId(memberId).forEach(pinCommandService::decreaseReportCount);
        reportRepository.findReportedMemberIdsByReporterId(memberId).forEach(memberCommandService::decreaseReportCount);
        reportRepository.deleteAllByReporterId(memberId);
    }

    @Override
    public void markPinReportsReviewed(Long pinId) {
        if (serviceNotificationsEnabled) {
            reportRepository.flush();
            resolutions.resolvePinReports(pinId);
        } else {
            reportRepository.markReviewedByReportedPinId(pinId);
        }
    }

    @Override
    public void markMemberReportsReviewed(Long memberId) {
        if (serviceNotificationsEnabled) {
            reportRepository.flush();
            resolutions.resolveMemberReports(memberId);
        } else {
            reportRepository.markReviewedByReportedMemberId(memberId);
        }
    }

    @EventListener
    public void handlePinSanction(PinReportsResolvedEvent event) {
        if (serviceNotificationsEnabled) {
            resolutions.resolvePinReports(event.pinId());
        }
    }

    private void saveReport(Report report, ReportErrorCode duplicateErrorCode) {
        try {
            reportRepository.saveAndFlush(report);
        } catch (DataIntegrityViolationException exception) {
            // 동시 요청이 사전 중복 검사를 통과해도 DB 유니크 인덱스에서 최종 차단한다.
            throw new ReportException(duplicateErrorCode, exception);
        }
    }
}
