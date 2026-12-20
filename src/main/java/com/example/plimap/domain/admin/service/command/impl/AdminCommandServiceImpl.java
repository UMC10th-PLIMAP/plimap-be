package com.example.plimap.domain.admin.service.command.impl;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.entity.AdminActionLog;
import com.example.plimap.domain.admin.entity.PenaltyHistory;
import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.admin.enums.AdminActionTargetType;
import com.example.plimap.domain.admin.enums.PenaltySanction;
import com.example.plimap.domain.admin.enums.PenaltyTargetType;
import com.example.plimap.domain.admin.exception.AdminErrorCode;
import com.example.plimap.domain.admin.exception.AdminException;
import com.example.plimap.domain.admin.repository.AdminActionLogRepository;
import com.example.plimap.domain.admin.repository.PenaltyHistoryRepository;
import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.auth.service.query.AuthQueryService;
import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.enums.MagazineSyncStatus;
import com.example.plimap.domain.home.service.command.MagazineCommandService;
import com.example.plimap.domain.home.service.command.WeeklyTrackRankingCommandService;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.member.exception.MemberErrorCode;
import com.example.plimap.domain.member.exception.MemberException;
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
import com.example.plimap.domain.track.service.command.TrackManagementCommandService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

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
    private final AdminActionLogRepository adminActionLogRepository;
    private final PenaltyHistoryRepository penaltyHistoryRepository;
    private final WeeklyTrackRankingCommandService weeklyTrackRankingCommandService;
    private final TrackManagementCommandService trackManagementCommandService;
    private final MagazineCommandService magazineCommandService;

    @Override
    public void reviewPinReport(Long adminId, Long pinId, boolean grantPenalty) {
        if (grantPenalty) {
            // 벌점 부여는 사유(어떤 신고를 근거로 삼는지)·기간을 admin이 직접 고르는
            // grantPinSanction()으로 이전됐다. 이 API는 반려 전용으로만 남는다.
            throw new AdminException(AdminErrorCode.PENALTY_GRANT_NOT_SUPPORTED);
        }
        dismissPinReports(adminId, pinId, null);
    }

    @Override
    public void reviewProfileReport(Long adminId, Long memberId, boolean grantPenalty) {
        if (grantPenalty) {
            // 벌점 부여는 admin이 사유(category/detail)·기간을 직접 작성하는
            // grantMemberSanction()으로 이전됐다. 이 API는 반려 전용으로만 남는다.
            throw new AdminException(AdminErrorCode.PENALTY_GRANT_NOT_SUPPORTED);
        }
        dismissProfileReports(adminId, memberId, null);
    }

    @Override
    public void grantPinSanction(Long adminId, Long pinId, Long reportId, SuspensionPeriod period) {
        ReportReason reason = reportQueryService.getReasonById(reportId);
        if (!pinId.equals(reason.pinId())) {
            throw new ReportException(ReportErrorCode.REPORT_PIN_MISMATCH);
        }

        Pin pin = pinQueryService.getActivePin(pinId);
        Long ownerId = pin.getMember().getId();
        // processPinReport와 같이 회원 잠금을 핀 잠금보다 먼저 얻어 v1·v2 동시 처리의 교착을 막는다.
        boolean withdrawn = memberCommandService.applySanction(ownerId, period, reason.category(), reason.detail());
        // 핀 삭제와 함께 그 핀의 신고도 삭제된다(정책 1-5). 처리 완료 표시 대신 신고 수를 이력에 남긴다.
        int resolvedReports = (int) reportQueryService.countPinReports(pinId);
        pinCommandService.penalizePin(pinId);
        recordPenalty(adminId, memberQueryService.getMemberById(ownerId), PenaltyTargetType.PIN, pinId,
                PenaltySanction.bySanction(period, withdrawn), null, resolvedReports);
        // 로그는 회원 하드 삭제 전에 남긴다. 로그에는 회원 FK가 없어 탈퇴 뒤에도 남는다.
        // 핀 신고 기록은 핀 삭제와 함께 지워지므로 제재 근거인 사유 카테고리를 요약에 함께 남긴다.
        recordAction(adminId, AdminAction.PIN_PENALTY, AdminActionTargetType.PIN, pinId, ownerId,
                sanctionSummary(period, withdrawn) + " · 사유 " + categoryLabel(reason.category()) + " · 신고 #" + reportId);
        if (withdrawn) {
            memberWithdrawalCommandService.withdrawByPenalty(ownerId);
        }
    }

    @Override
    public void grantMemberSanction(Long adminId, Long memberId, SuspensionPeriod period, ReportCategory reasonCategory, String reasonDetail) {
        String newNickname = memberQueryService.pickAvailablePenaltyNickname();
        memberCommandService.replacePenalizedNickname(memberId, newNickname);
        // replacePenalizedNickname이 신고 누적을 0으로 초기화하므로 그 신고들은 처리 완료로 표시한다.
        reportCommandService.markMemberReportsReviewed(memberId);

        boolean withdrawn = memberCommandService.applySanction(memberId, period, reasonCategory, reasonDetail);
        recordPenalty(adminId, memberQueryService.getMemberById(memberId), PenaltyTargetType.PROFILE, memberId,
                PenaltySanction.bySanction(period, withdrawn), null, 0);
        recordAction(adminId, AdminAction.PROFILE_PENALTY, AdminActionTargetType.MEMBER, memberId, memberId,
                sanctionSummary(period, withdrawn) + " · 사유 " + categoryLabel(reasonCategory) + " · 닉네임 변경");
        if (withdrawn) {
            memberWithdrawalCommandService.withdrawByPenalty(memberId);
        }
    }

    @Override
    public AdminResponse.PinReportResult processPinReport(Long adminId, Long pinId, boolean grantPenalty,
                                                          ReportCategory category, String detail, String memo) {
        if (!grantPenalty) {
            dismissPinReports(adminId, pinId, memo);
            return null;
        }
        Long authorId = pinQueryService.getActivePin(pinId).getMember().getId();
        // 벌점 적용(회원 잠금)을 핀 잠금보다 먼저 한다. 자동 탈퇴가 같은 회원의 다른 핀을 지울 때와
        // 잠금 순서가 같아 교착되지 않는다.
        boolean withdrawn = memberCommandService.applyPenalty(authorId, category, detail);
        // 핀을 잠가 삭제하므로 같은 핀에 동시에 벌점을 부여하면 나중 요청은 404가 되고 벌점도 함께 롤백된다.
        // 핀 삭제와 함께 그 핀의 신고도 삭제된다(정책 1-5). 처리 완료 집계를 위해 신고 수를 이력에 남긴다.
        int resolvedReports = (int) reportQueryService.countPinReports(pinId);
        pinCommandService.penalizePin(pinId);

        Member author = memberQueryService.getMemberById(authorId);
        AdminResponse.PinReportResult result = AdminResponse.PinReportResult.of(author, withdrawn);
        recordPenalty(adminId, author, PenaltyTargetType.PIN, pinId,
                PenaltySanction.byPenalty(author.getLastPenaltyPeriod(), withdrawn), memo, resolvedReports);
        // 로그는 회원 하드 삭제 전에 남긴다. 로그에는 회원 FK가 없어 탈퇴 뒤에도 남는다.
        recordAction(adminId, AdminAction.PIN_PENALTY, AdminActionTargetType.PIN, pinId, authorId,
                penaltySummary(author, withdrawn) + " · 사유 " + categoryLabel(category), memo);
        if (withdrawn) {
            memberWithdrawalCommandService.withdrawByPenalty(authorId);
        }
        return result;
    }

    @Override
    public AdminResponse.ProfileReportResult processProfileReport(Long adminId, Long memberId, boolean grantPenalty,
                                                                  ReportCategory category, String detail,
                                                                  String memo) {
        if (!grantPenalty) {
            dismissProfileReports(adminId, memberId, memo);
            return null;
        }
        // 신고 사유와 관계없이 사진·자기소개 삭제와 닉네임 변경을 함께 한다(ADM-04 정책 2).
        memberCommandService.penalizeProfile(memberId, memberQueryService.pickAvailablePenaltyNickname());
        reportCommandService.markMemberReportsReviewed(memberId);

        boolean withdrawn = memberCommandService.applyPenalty(memberId, category, detail);
        Member member = memberQueryService.getMemberById(memberId);
        AdminResponse.ProfileReportResult result = AdminResponse.ProfileReportResult.of(member, withdrawn);
        recordPenalty(adminId, member, PenaltyTargetType.PROFILE, memberId,
                PenaltySanction.byPenalty(member.getLastPenaltyPeriod(), withdrawn), memo, 0);
        recordAction(adminId, AdminAction.PROFILE_PENALTY, AdminActionTargetType.MEMBER, memberId, memberId,
                penaltySummary(member, withdrawn) + " · 사유 " + categoryLabel(category) + " · 프로필 초기화", memo);
        if (withdrawn) {
            memberWithdrawalCommandService.withdrawByPenalty(memberId);
        }
        return result;
    }

    @Override
    public AdminResponse.MemberDetail regenerateMemberNickname(Long adminId, Long memberId) {
        String newNickname = memberQueryService.pickAvailablePenaltyNickname();
        memberCommandService.regenerateNickname(memberId, newNickname);
        recordAction(adminId, AdminAction.NICKNAME_REGENERATE, AdminActionTargetType.MEMBER, memberId, memberId, "닉네임 재생성");

        Member updated = memberQueryService.getMemberById(memberId);
        String email = authQueryService.findEmailByMemberId(memberId).orElse(null);
        return AdminResponse.MemberDetail.from(updated, email);
    }

    @Override
    public AdminResponse.MemberInternal changeMemberInternal(Long adminId, Long memberId, boolean internal) {
        memberCommandService.changeInternal(memberId, internal);
        recordAction(adminId, AdminAction.MEMBER_INTERNAL_CHANGE, AdminActionTargetType.MEMBER, memberId, memberId,
                internal ? "내부 계정 지정" : "내부 계정 해제");
        return new AdminResponse.MemberInternal(memberId, internal);
    }

    @Override
    public AdminResponse.MemberEmail viewMemberEmail(Long adminId, Long memberId) {
        Member member = memberQueryService.getMemberById(memberId);
        if (member.getDeletedAt() != null || member.getStatus() == MemberStatus.WITHDRAWN) {
            throw new MemberException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
        String email = authQueryService.findEmailByMemberId(memberId).orElse(null);
        // 원문은 로그에 남기지 않는다(ADM-08 정책 3).
        recordAction(adminId, AdminAction.MEMBER_EMAIL_VIEW, AdminActionTargetType.MEMBER, memberId, memberId,
                "이메일 원문 열람");
        return new AdminResponse.MemberEmail(email);
    }

    @Override
    public void recordAdminLogin(Long adminId) {
        // 대상 회원 ID로 찾을 때 관리자 본인의 로그인이 섞이지 않게 target_member_id는 비운다(관리자 ID로 찾는다).
        recordAction(adminId, AdminAction.ADMIN_LOGIN, AdminActionTargetType.MEMBER, adminId, null, "관리자 로그인");
    }

    private void dismissPinReports(Long adminId, Long pinId, String memo) {
        pinCommandService.resetPinReportCount(pinId);
        reportCommandService.markPinReportsReviewed(pinId);
        // 반려는 핀을 다시 조회하지 않으므로 작성자 ID는 남기지 않는다(대상 핀 ID로 찾는다).
        recordAction(adminId, AdminAction.PIN_REPORT_DISMISS, AdminActionTargetType.PIN, pinId, null, "신고 반려", memo);
    }

    private void dismissProfileReports(Long adminId, Long memberId, String memo) {
        memberCommandService.resetReportCount(memberId);
        // 신고 누적만 0으로 되돌리고 신고 기록은 남겨 같은 신고자의 재신고를 막는다.
        reportCommandService.markMemberReportsReviewed(memberId);
        recordAction(adminId, AdminAction.PROFILE_REPORT_DISMISS, AdminActionTargetType.MEMBER, memberId, memberId,
                "신고 반려", memo);
    }

    @Override
    public void excludeRankingTrack(Long adminId, Long trackId, String reason) {
        if (weeklyTrackRankingCommandService.excludeTrack(trackId, adminId, reason)) {
            recordAction(adminId, AdminAction.RANKING_TRACK_EXCLUDE, AdminActionTargetType.TRACK, trackId, null,
                    "주간 랭킹 제외", reason);
        }
    }

    @Override
    public void includeRankingTrack(Long adminId, Long trackId) {
        if (weeklyTrackRankingCommandService.includeTrack(trackId)) {
            recordAction(adminId, AdminAction.RANKING_TRACK_INCLUDE, AdminActionTargetType.TRACK, trackId, null,
                    "주간 랭킹 제외 해제");
        }
    }

    @Override
    public void updateMagazineVisible(Long adminId, Long postId, boolean visible) {
        if (magazineCommandService.updateVisible(postId, visible)) {
            recordAction(adminId, AdminAction.MAGAZINE_VISIBILITY, AdminActionTargetType.MAGAZINE_POST, postId,
                    null, visible ? "매거진 노출" : "매거진 숨김");
        }
    }

    // 인스타그램 호출을 관리자 트랜잭션 안에서 기다리지 않도록 트랜잭션 없이 실행한다.
    // 동기화 결과는 MagazineCommandService가 따로 커밋하고, 로그는 save()의 자체 트랜잭션으로 남긴다.
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MagazineOverview.Sync syncMagazine(Long adminId) {
        MagazineOverview.Sync result = magazineCommandService.sync();
        recordAction(adminId, AdminAction.MAGAZINE_SYNC, AdminActionTargetType.MAGAZINE_POST, "instagram", null,
                result.status() == MagazineSyncStatus.SUCCESS ? "매거진 동기화 성공" : "매거진 동기화 실패");
        return result;
    }

    @Override
    public void saveGenreMapping(Long adminId, String itunesGenre, Long genreId) {
        String genreName = genreName(genreId);
        trackManagementCommandService.saveGenreMapping(itunesGenre, genreId, adminId);
        recordAction(adminId, AdminAction.GENRE_MAPPING_CHANGE, AdminActionTargetType.GENRE_MAPPING, itunesGenre,
                null, "장르 매핑: " + (genreName == null ? "매핑 안 함" : genreName));
    }

    @Override
    public void overrideTrackGenre(Long adminId, Long trackId, Long genreId) {
        String genreName = genreName(genreId);
        trackManagementCommandService.overrideGenre(trackId, genreId);
        recordAction(adminId, AdminAction.TRACK_GENRE_OVERRIDE, AdminActionTargetType.TRACK, trackId, null,
                genreName == null ? "곡 장르 지정 해제" : "곡 장르 지정: " + genreName);
    }

    @Override
    public void changeTrackYoutubeVideo(Long adminId, Long trackId, String youtubeVideoId) {
        String previous = trackManagementCommandService.changeYoutubeVideo(trackId, youtubeVideoId);
        if (!previous.equals(youtubeVideoId)) {
            recordAction(adminId, AdminAction.TRACK_VIDEO_CHANGE, AdminActionTargetType.TRACK, trackId, null,
                    "영상 교체: " + previous + " → " + youtubeVideoId);
        }
    }

    @Override
    public void clearTrackPlaybackFailure(Long adminId, Long trackId) {
        if (trackManagementCommandService.clearPlaybackFailure(trackId)) {
            recordAction(adminId, AdminAction.TRACK_PLAYBACK_FAILURE_CLEAR, AdminActionTargetType.TRACK, trackId,
                    null, "재생 실패 캐시 초기화");
        }
    }

    // 선택지(활성 플리맵 장르)에 없는 장르는 400. null은 해제라 이름도 null이다.
    private String genreName(Long genreId) {
        if (genreId == null) {
            return null;
        }
        return memberQueryService.findActiveGenres().stream()
                .filter(genre -> genre.genreId().equals(genreId))
                .findFirst()
                .orElseThrow(() -> new AdminException(AdminErrorCode.INVALID_GENRE))
                .name();
    }

    // 처리 후 누적 벌점을 함께 남긴다. 자동 탈퇴하면 회원 하드 삭제와 함께 DB에서 지워진다(정책 2-2).
    private void recordPenalty(Long adminId, Member member, PenaltyTargetType targetType, Long targetId,
                               PenaltySanction sanction, String memo, int resolvedReportCount) {
        penaltyHistoryRepository.save(PenaltyHistory.create(member.getId(), targetType, targetId,
                member.getPenaltyPoint(), sanction, adminId, memo, resolvedReportCount));
    }

    private void recordAction(Long adminId, AdminAction action, AdminActionTargetType targetType, Object targetId,
                     Long targetMemberId, String summary) {
        recordAction(adminId, action, targetType, targetId, targetMemberId, summary, null);
    }

    // 처리와 같은 트랜잭션에서 저장한다. 저장이 실패하면 처리도 롤백된다(ADM-08 정책 2).
    private void recordAction(Long adminId, AdminAction action, AdminActionTargetType targetType, Object targetId,
                     Long targetMemberId, String summary, String memo) {
        adminActionLogRepository.save(AdminActionLog.create(
                adminId, action, targetType, targetId, targetMemberId, summary, memo, currentRequestIp()));
    }

    // 벌점 단계로 정한 제재를 요약한다. 예: "벌점 2점 · 3일 정지", "벌점 4점 · 자동 탈퇴"
    private static String penaltySummary(Member member, boolean withdrawn) {
        String point = "벌점 " + member.getPenaltyPoint() + "점 · ";
        return withdrawn ? point + "자동 탈퇴" : point + periodLabel(member.getLastPenaltyPeriod());
    }

    // 상세 사유 원문(detail)은 개인정보가 섞일 수 있어 남기지 않는다(ADM-08 정책 3).
    private static String categoryLabel(ReportCategory category) {
        return switch (category) {
            case PERSONAL_INFORMATION_EXPOSURE -> "개인정보노출";
            case OBSCENE_OR_HARMFUL -> "음란·유해";
            case ABUSE_OR_HATE_SPEECH -> "욕설·혐오 표현";
            case COMMERCIAL_OR_PROMOTIONAL -> "상업적·홍보성";
            case OTHER -> "기타";
        };
    }

    private static String sanctionSummary(SuspensionPeriod period, boolean withdrawn) {
        if (period.isPermanent()) {
            return "영구 제재 · 탈퇴";
        }
        if (withdrawn) {
            return "벌점 누적 자동 탈퇴";
        }
        return periodLabel(period);
    }

    private static String periodLabel(SuspensionPeriod period) {
        return switch (period) {
            case ONE_DAY -> "1일 정지";
            case THREE_DAYS -> "3일 정지";
            case FIVE_DAYS -> "5일 정지";
            case PERMANENT -> "영구 정지";
        };
    }

    // server.forward-headers-strategy=framework라 프록시 뒤에서도 getRemoteAddr()가 클라이언트 IP를 준다.
    private static String currentRequestIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            return request.getRemoteAddr();
        }
        return null;
    }
}
