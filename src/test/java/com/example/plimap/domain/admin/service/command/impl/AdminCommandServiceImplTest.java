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
import com.example.plimap.domain.auth.service.query.AuthQueryService;
import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.enums.MagazineSyncStatus;
import com.example.plimap.domain.home.service.command.MagazineCommandService;
import com.example.plimap.domain.home.service.command.WeeklyTrackRankingCommandService;
import com.example.plimap.domain.member.dto.GenreOption;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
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
import com.example.plimap.domain.report.exception.ReportException;
import com.example.plimap.domain.report.service.command.ReportCommandService;
import com.example.plimap.domain.report.service.query.ReportQueryService;
import com.example.plimap.domain.track.service.command.TrackManagementCommandService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminCommandServiceImplTest {

    private static final Long ADMIN_ID = 999L;

    private static final Long PIN_ID = 10L;
    private static final Long MEMBER_ID = 1L;
    private static final Long REPORT_ID = 100L;

    @InjectMocks
    private AdminCommandServiceImpl adminCommandService;

    @Mock
    private PinQueryService pinQueryService;

    @Mock
    private PinCommandService pinCommandService;

    @Mock
    private MemberQueryService memberQueryService;

    @Mock
    private MemberCommandService memberCommandService;

    @Mock
    private MemberWithdrawalCommandService memberWithdrawalCommandService;

    @Mock
    private ReportCommandService reportCommandService;

    @Mock
    private ReportQueryService reportQueryService;

    @Mock
    private AuthQueryService authQueryService;

    @Mock
    private AdminActionLogRepository adminActionLogRepository;

    @Mock
    private WeeklyTrackRankingCommandService weeklyTrackRankingCommandService;

    @Mock
    private MagazineCommandService magazineCommandService;

    @Mock
    private TrackManagementCommandService trackManagementCommandService;

    @Mock
    private PenaltyHistoryRepository penaltyHistoryRepository;

    @Test
    void 핀_신고를_반려하면_신고누적만_초기화한다() {
        adminCommandService.reviewPinReport(ADMIN_ID, PIN_ID, false);

        verify(pinCommandService).resetPinReportCount(PIN_ID);
        verify(reportCommandService).markPinReportsReviewed(PIN_ID);
        verify(pinQueryService, never()).getActivePin(PIN_ID);
        AdminActionLog log = savedLog();
        assertThat(log.getAdminId()).isEqualTo(ADMIN_ID);
        assertThat(log.getAction()).isEqualTo(AdminAction.PIN_REPORT_DISMISS);
        assertThat(log.getTargetType()).isEqualTo(AdminActionTargetType.PIN);
        assertThat(log.getTargetId()).isEqualTo(String.valueOf(PIN_ID));
        verifyNoInteractions(memberCommandService);
    }

    @Test
    void 핀_신고_검토_API에_벌점_부여를_요청하면_거부된다() {
        assertThatThrownBy(() -> adminCommandService.reviewPinReport(ADMIN_ID, PIN_ID, true))
                .isInstanceOf(AdminException.class);

        verifyNoInteractions(pinCommandService, memberCommandService, reportCommandService);
    }

    @Test
    void 프로필_신고를_반려하면_신고누적을_초기화하고_신고를_처리완료로_표시한다() {
        adminCommandService.reviewProfileReport(ADMIN_ID, MEMBER_ID, false);

        verify(memberCommandService).resetReportCount(MEMBER_ID);
        verify(reportCommandService).markMemberReportsReviewed(MEMBER_ID);
        verifyNoInteractions(memberQueryService);
    }

    @Test
    void 프로필_신고_검토_API에_벌점_부여를_요청하면_거부된다() {
        assertThatThrownBy(() -> adminCommandService.reviewProfileReport(ADMIN_ID, MEMBER_ID, true))
                .isInstanceOf(AdminException.class);

        verifyNoInteractions(memberCommandService, memberQueryService, adminActionLogRepository);
    }

    @Test
    void 핀_최종_제재를_부여하면_핀을_삭제하고_지목한_신고_사유로_작성자_벌점을_올린다() {
        Member owner = Member.builder().nickname("작성자").build();
        ReflectionTestUtils.setField(owner, "id", MEMBER_ID);
        Pin pin = Pin.builder().member(owner).build();
        ReportReason reason = new ReportReason(
                REPORT_ID, PIN_ID, ReportCategory.ABUSE_OR_HATE_SPEECH, null, "신고자", Instant.now());
        when(reportQueryService.getReasonById(REPORT_ID)).thenReturn(reason);
        when(pinQueryService.getActivePin(PIN_ID)).thenReturn(pin);
        when(memberCommandService.applySanction(MEMBER_ID, SuspensionPeriod.THREE_DAYS, ReportCategory.ABUSE_OR_HATE_SPEECH, null))
                .thenReturn(false);
        ReflectionTestUtils.setField(owner, "penaltyPoint", 2);
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(owner);

        adminCommandService.grantPinSanction(ADMIN_ID, PIN_ID, REPORT_ID, SuspensionPeriod.THREE_DAYS);

        verify(pinCommandService).penalizePin(PIN_ID);
        verify(reportCommandService, never()).markPinReportsReviewed(PIN_ID);
        verify(memberCommandService).applySanction(MEMBER_ID, SuspensionPeriod.THREE_DAYS, ReportCategory.ABUSE_OR_HATE_SPEECH, null);
        verifyNoInteractions(memberWithdrawalCommandService);
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.PIN_PENALTY);
        assertThat(log.getTargetMemberId()).isEqualTo(MEMBER_ID);
        assertThat(log.getSummary()).isEqualTo("3일 정지 · 사유 욕설·혐오 표현 · 신고 #" + REPORT_ID);
        PenaltyHistory history = savedHistory();
        assertThat(history.getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(history.getTargetType()).isEqualTo(PenaltyTargetType.PIN);
        assertThat(history.getTargetId()).isEqualTo(PIN_ID);
        assertThat(history.getPointAfter()).isEqualTo(2);
        assertThat(history.getSanction()).isEqualTo(PenaltySanction.SUSPEND_3D);
        assertThat(history.getAdminId()).isEqualTo(ADMIN_ID);
        assertThat(history.getMemo()).isNull();
    }

    @Test
    void 핀_최종_제재_시_다른_핀의_신고를_지목하면_거부된다() {
        ReportReason reasonForOtherPin = new ReportReason(
                REPORT_ID, 999L, ReportCategory.OTHER, "상세", "신고자", Instant.now());
        when(reportQueryService.getReasonById(REPORT_ID)).thenReturn(reasonForOtherPin);

        assertThatThrownBy(() -> adminCommandService.grantPinSanction(ADMIN_ID, PIN_ID, REPORT_ID, SuspensionPeriod.ONE_DAY))
                .isInstanceOf(ReportException.class);

        verifyNoInteractions(pinQueryService, pinCommandService, memberCommandService);
    }

    @Test
    void 핀_최종_제재로_4점에_도달하면_자동_탈퇴한다() {
        Member owner = Member.builder().nickname("작성자").build();
        ReflectionTestUtils.setField(owner, "id", MEMBER_ID);
        Pin pin = Pin.builder().member(owner).build();
        ReportReason reason = new ReportReason(
                REPORT_ID, PIN_ID, ReportCategory.OBSCENE_OR_HARMFUL, null, "신고자", Instant.now());
        when(reportQueryService.getReasonById(REPORT_ID)).thenReturn(reason);
        when(pinQueryService.getActivePin(PIN_ID)).thenReturn(pin);
        when(memberCommandService.applySanction(MEMBER_ID, SuspensionPeriod.FIVE_DAYS, ReportCategory.OBSCENE_OR_HARMFUL, null))
                .thenReturn(true);
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(owner);

        adminCommandService.grantPinSanction(ADMIN_ID, PIN_ID, REPORT_ID, SuspensionPeriod.FIVE_DAYS);

        InOrder order = inOrder(pinCommandService, memberCommandService, adminActionLogRepository,
                memberWithdrawalCommandService);
        // 회원 잠금(applySanction)을 핀 잠금(penalizePin)보다 먼저 얻는다.
        order.verify(memberCommandService).applySanction(MEMBER_ID, SuspensionPeriod.FIVE_DAYS, ReportCategory.OBSCENE_OR_HARMFUL, null);
        order.verify(pinCommandService).penalizePin(PIN_ID);
        order.verify(adminActionLogRepository).save(any(AdminActionLog.class));
        order.verify(memberWithdrawalCommandService).withdrawByPenalty(MEMBER_ID);
        assertThat(savedLog().getSummary()).isEqualTo("벌점 누적 자동 탈퇴 · 사유 음란·유해 · 신고 #" + REPORT_ID);
        assertThat(savedHistory().getSanction()).isEqualTo(PenaltySanction.AUTO_WITHDRAW);
    }

    @Test
    void 프로필_최종_제재를_부여하면_닉네임을_치환하고_작성한_사유로_벌점을_올린다() {
        when(memberQueryService.pickAvailablePenaltyNickname()).thenReturn("참새");
        when(memberCommandService.applySanction(MEMBER_ID, SuspensionPeriod.ONE_DAY, ReportCategory.COMMERCIAL_OR_PROMOTIONAL, null))
                .thenReturn(false);
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(memberWithId());

        adminCommandService.grantMemberSanction(ADMIN_ID, MEMBER_ID, SuspensionPeriod.ONE_DAY, ReportCategory.COMMERCIAL_OR_PROMOTIONAL, null);

        verify(memberCommandService).replacePenalizedNickname(MEMBER_ID, "참새");
        verify(reportCommandService).markMemberReportsReviewed(MEMBER_ID);
        verify(memberCommandService).applySanction(MEMBER_ID, SuspensionPeriod.ONE_DAY, ReportCategory.COMMERCIAL_OR_PROMOTIONAL, null);
        verifyNoInteractions(memberWithdrawalCommandService, pinCommandService);
        PenaltyHistory history = savedHistory();
        assertThat(history.getTargetType()).isEqualTo(PenaltyTargetType.PROFILE);
        assertThat(history.getSanction()).isEqualTo(PenaltySanction.SUSPEND_1D);
    }

    // 사유(category/detail) 정합성 검증은 AdminReqDTO.MemberSanctionDecision의 @AssertTrue로 이동됨
    // (ReportRequest.Create.isDetailValid()와 동일 패턴) — AdminControllerTest에서 검증한다.

    @Test
    void 프로필_최종_제재를_영구로_선택하면_4점_미만이어도_즉시_자동_탈퇴한다() {
        when(memberQueryService.pickAvailablePenaltyNickname()).thenReturn("참새");
        when(memberCommandService.applySanction(MEMBER_ID, SuspensionPeriod.PERMANENT, ReportCategory.OTHER, "심각한 위반"))
                .thenReturn(true);
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(memberWithId());

        adminCommandService.grantMemberSanction(ADMIN_ID, MEMBER_ID, SuspensionPeriod.PERMANENT, ReportCategory.OTHER, "심각한 위반");

        verify(memberWithdrawalCommandService).withdrawByPenalty(MEMBER_ID);
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.PROFILE_PENALTY);
        assertThat(log.getSummary()).isEqualTo("영구 제재 · 탈퇴 · 사유 기타 · 닉네임 변경");
        assertThat(log.getSummary()).doesNotContain("심각한 위반");
        assertThat(savedHistory().getSanction()).isEqualTo(PenaltySanction.PERMANENT_WITHDRAW);
    }

    @Test
    void 닉네임_강제_재생성은_벌점_없이_닉네임만_치환한다() {
        Member updated = Member.builder().nickname("참새").build();
        ReflectionTestUtils.setField(updated, "id", MEMBER_ID);
        when(memberQueryService.pickAvailablePenaltyNickname()).thenReturn("참새");
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(updated);
        when(authQueryService.findEmailByMemberId(MEMBER_ID)).thenReturn(Optional.of("a@example.com"));

        AdminResponse.MemberDetail result = adminCommandService.regenerateMemberNickname(ADMIN_ID, MEMBER_ID);

        verify(memberCommandService).regenerateNickname(MEMBER_ID, "참새");
        verify(memberCommandService, never()).applySanction(any(), any(), any(), any());
        assertThat(result.nickname()).isEqualTo("참새");
        assertThat(result.email()).isEqualTo("a@example.com");
        verifyNoInteractions(memberWithdrawalCommandService, reportCommandService, pinCommandService);
        assertThat(savedLog().getAction()).isEqualTo(AdminAction.NICKNAME_REGENERATE);
    }

    @Test
    void v2_핀_신고를_문제없음으로_처리하면_메모를_로그에_남기고_결과는_없다() {
        AdminResponse.PinReportResult result =
                adminCommandService.processPinReport(ADMIN_ID, PIN_ID, false, null, null, "오해 신고");

        assertThat(result).isNull();
        verify(pinCommandService).resetPinReportCount(PIN_ID);
        verify(reportCommandService).markPinReportsReviewed(PIN_ID);
        verifyNoInteractions(memberCommandService);
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.PIN_REPORT_DISMISS);
        assertThat(log.getMemo()).isEqualTo("오해 신고");
    }

    @Test
    void v2_핀_벌점은_벌점_단계로_정지하고_처리_후_작성자_상태를_반환한다() {
        Member author = Member.create(MemberRole.USER);
        ReflectionTestUtils.setField(author, "id", MEMBER_ID);
        ReflectionTestUtils.setField(author, "penaltyPoint", 1);
        author.applyPenalty(ReportCategory.ABUSE_OR_HATE_SPEECH, null); // 서비스가 적용한 결과(2점, 3일 정지)
        when(pinQueryService.getActivePin(PIN_ID)).thenReturn(Pin.builder().member(author).build());
        when(memberCommandService.applyPenalty(MEMBER_ID, ReportCategory.ABUSE_OR_HATE_SPEECH, null)).thenReturn(false);
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(author);

        AdminResponse.PinReportResult result = adminCommandService.processPinReport(
                ADMIN_ID, PIN_ID, true, ReportCategory.ABUSE_OR_HATE_SPEECH, null, "욕설");

        // 회원을 핀보다 먼저 잠가 자동 탈퇴와 다른 핀 처리의 교착을 막는다.
        InOrder order = inOrder(pinCommandService, memberCommandService);
        order.verify(memberCommandService).applyPenalty(MEMBER_ID, ReportCategory.ABUSE_OR_HATE_SPEECH, null);
        order.verify(pinCommandService).penalizePin(PIN_ID);
        assertThat(result.authorPenaltyPoint()).isEqualTo(2);
        assertThat(result.authorStatus()).isEqualTo(MemberStatus.SUSPENDED);
        assertThat(result.suspendedUntil()).isEqualTo(author.getSuspendedUntil());
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.PIN_PENALTY);
        assertThat(log.getTargetMemberId()).isEqualTo(MEMBER_ID);
        assertThat(log.getSummary()).isEqualTo("벌점 2점 · 3일 정지 · 사유 욕설·혐오 표현");
        assertThat(log.getMemo()).isEqualTo("욕설");
        verify(memberWithdrawalCommandService, never()).withdrawByPenalty(any());
        PenaltyHistory history = savedHistory();
        assertThat(history.getTargetType()).isEqualTo(PenaltyTargetType.PIN);
        assertThat(history.getPointAfter()).isEqualTo(2);
        assertThat(history.getSanction()).isEqualTo(PenaltySanction.SUSPEND_3D);
        assertThat(history.getMemo()).isEqualTo("욕설");
    }

    @Test
    void v2_핀_벌점으로_4점이_되면_로그를_남긴_뒤_자동_탈퇴하고_WITHDRAWN을_반환한다() {
        Member author = Member.create(MemberRole.USER);
        ReflectionTestUtils.setField(author, "id", MEMBER_ID);
        ReflectionTestUtils.setField(author, "penaltyPoint", 4);
        when(pinQueryService.getActivePin(PIN_ID)).thenReturn(Pin.builder().member(author).build());
        when(memberCommandService.applyPenalty(MEMBER_ID, ReportCategory.OBSCENE_OR_HARMFUL, null)).thenReturn(true);
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(author);

        AdminResponse.PinReportResult result = adminCommandService.processPinReport(
                ADMIN_ID, PIN_ID, true, ReportCategory.OBSCENE_OR_HARMFUL, null, null);

        assertThat(result.authorPenaltyPoint()).isEqualTo(4);
        assertThat(result.authorStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(result.suspendedUntil()).isNull();
        InOrder order = inOrder(adminActionLogRepository, memberWithdrawalCommandService);
        order.verify(adminActionLogRepository).save(any());
        order.verify(memberWithdrawalCommandService).withdrawByPenalty(MEMBER_ID);
        assertThat(savedLog().getSummary()).isEqualTo("벌점 4점 · 자동 탈퇴 · 사유 음란·유해");
        // 이력은 탈퇴 전에 저장하고, 회원 하드 삭제 때 DB에서 함께 지워진다.
        InOrder historyOrder = inOrder(penaltyHistoryRepository, memberWithdrawalCommandService);
        historyOrder.verify(penaltyHistoryRepository).save(any());
        historyOrder.verify(memberWithdrawalCommandService).withdrawByPenalty(MEMBER_ID);
        assertThat(savedHistory().getSanction()).isEqualTo(PenaltySanction.AUTO_WITHDRAW);
    }

    @Test
    void v2_프로필_벌점은_프로필을_초기화하고_새_닉네임과_상태를_반환한다() {
        Member member = Member.create(MemberRole.USER);
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
        member.penalizeProfile("착한뱁새");
        member.applyPenalty(ReportCategory.COMMERCIAL_OR_PROMOTIONAL, null); // 1점, 1일 정지
        when(memberQueryService.pickAvailablePenaltyNickname()).thenReturn("착한뱁새");
        when(memberCommandService.applyPenalty(MEMBER_ID, ReportCategory.COMMERCIAL_OR_PROMOTIONAL, null)).thenReturn(false);
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(member);

        AdminResponse.ProfileReportResult result = adminCommandService.processProfileReport(
                ADMIN_ID, MEMBER_ID, true, ReportCategory.COMMERCIAL_OR_PROMOTIONAL, null, "홍보 계정");

        InOrder order = inOrder(memberCommandService, reportCommandService);
        order.verify(memberCommandService).penalizeProfile(MEMBER_ID, "착한뱁새");
        order.verify(reportCommandService).markMemberReportsReviewed(MEMBER_ID);
        order.verify(memberCommandService).applyPenalty(MEMBER_ID, ReportCategory.COMMERCIAL_OR_PROMOTIONAL, null);
        assertThat(result.newNickname()).isEqualTo("착한뱁새");
        assertThat(result.penaltyPoint()).isEqualTo(1);
        assertThat(result.status()).isEqualTo(MemberStatus.SUSPENDED);
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.PROFILE_PENALTY);
        assertThat(log.getSummary()).isEqualTo("벌점 1점 · 1일 정지 · 사유 상업적·홍보성 · 프로필 초기화");
        assertThat(log.getMemo()).isEqualTo("홍보 계정");
        PenaltyHistory history = savedHistory();
        assertThat(history.getTargetType()).isEqualTo(PenaltyTargetType.PROFILE);
        assertThat(history.getTargetId()).isEqualTo(MEMBER_ID);
        assertThat(history.getSanction()).isEqualTo(PenaltySanction.SUSPEND_1D);
        verify(memberWithdrawalCommandService, never()).withdrawByPenalty(any());
    }

    @Test
    void v2_프로필_신고를_문제없음으로_처리하면_프로필은_그대로다() {
        AdminResponse.ProfileReportResult result =
                adminCommandService.processProfileReport(ADMIN_ID, MEMBER_ID, false, null, null, null);

        assertThat(result).isNull();
        verify(memberCommandService).resetReportCount(MEMBER_ID);
        verify(reportCommandService).markMemberReportsReviewed(MEMBER_ID);
        verify(memberCommandService, never()).penalizeProfile(any(), any());
        assertThat(savedLog().getAction()).isEqualTo(AdminAction.PROFILE_REPORT_DISMISS);
    }

    @Test
    void 내부_계정을_지정하면_회원에_반영하고_활동_로그를_남긴다() {
        AdminResponse.MemberInternal result = adminCommandService.changeMemberInternal(ADMIN_ID, MEMBER_ID, true);

        verify(memberCommandService).changeInternal(MEMBER_ID, true);
        assertThat(result.isInternal()).isTrue();
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.MEMBER_INTERNAL_CHANGE);
        assertThat(log.getTargetMemberId()).isEqualTo(MEMBER_ID);
        assertThat(log.getSummary()).isEqualTo("내부 계정 지정");
    }

    @Test
    void 이메일_원문을_조회하면_열람을_기록하고_원문은_로그에_남기지_않는다() {
        Member member = Member.builder().nickname("회원").build();
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(member);
        when(authQueryService.findEmailByMemberId(MEMBER_ID)).thenReturn(Optional.of("hyerim@gmail.com"));

        AdminResponse.MemberEmail result = adminCommandService.viewMemberEmail(ADMIN_ID, MEMBER_ID);

        assertThat(result.email()).isEqualTo("hyerim@gmail.com");
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.MEMBER_EMAIL_VIEW);
        assertThat(log.getTargetMemberId()).isEqualTo(MEMBER_ID);
        assertThat(log.getSummary()).doesNotContain("hyerim");
    }

    @Test
    void 이전_정책으로_탈퇴한_회원의_이메일은_조회할_수_없다() {
        Member member = Member.builder().nickname("탈퇴회원").status(MemberStatus.WITHDRAWN).build();
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(member);

        assertThatThrownBy(() -> adminCommandService.viewMemberEmail(ADMIN_ID, MEMBER_ID))
                .isInstanceOfSatisfying(MemberException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));
        verifyNoInteractions(authQueryService, adminActionLogRepository);
    }

    @Test
    void 삭제된_회원의_이메일은_조회할_수_없다() {
        Member member = Member.builder().nickname("삭제회원").build();
        member.delete();
        when(memberQueryService.getMemberById(MEMBER_ID)).thenReturn(member);

        assertThatThrownBy(() -> adminCommandService.viewMemberEmail(ADMIN_ID, MEMBER_ID))
                .isInstanceOfSatisfying(MemberException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));
        verifyNoInteractions(authQueryService, adminActionLogRepository);
    }

    @Test
    void 관리자_로그인을_활동_로그에_남긴다() {
        adminCommandService.recordAdminLogin(ADMIN_ID);

        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.ADMIN_LOGIN);
        assertThat(log.getAdminId()).isEqualTo(ADMIN_ID);
        assertThat(log.getTargetType()).isEqualTo(AdminActionTargetType.MEMBER);
        assertThat(log.getTargetId()).isEqualTo(String.valueOf(ADMIN_ID));
        assertThat(log.getTargetMemberId()).isNull();
    }

    @Test
    void 랭킹_제외는_새로_제외했을_때만_활동_로그에_남긴다() {
        // given
        when(weeklyTrackRankingCommandService.excludeTrack(10L, ADMIN_ID, "반복 등록")).thenReturn(true);

        // when
        adminCommandService.excludeRankingTrack(ADMIN_ID, 10L, "반복 등록");

        // then
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.RANKING_TRACK_EXCLUDE);
        assertThat(log.getTargetType()).isEqualTo(AdminActionTargetType.TRACK);
        assertThat(log.getTargetId()).isEqualTo("10");
        assertThat(log.getMemo()).isEqualTo("반복 등록");
    }

    @Test
    void 이미_제외된_곡이나_제외되지_않은_곡의_해제는_활동_로그에_남기지_않는다() {
        // given
        when(weeklyTrackRankingCommandService.excludeTrack(10L, ADMIN_ID, null)).thenReturn(false);
        when(weeklyTrackRankingCommandService.includeTrack(11L)).thenReturn(false);

        // when
        adminCommandService.excludeRankingTrack(ADMIN_ID, 10L, null);
        adminCommandService.includeRankingTrack(ADMIN_ID, 11L);

        // then
        verifyNoInteractions(adminActionLogRepository);
    }

    @Test
    void 랭킹_제외_해제를_활동_로그에_남긴다() {
        // given
        when(weeklyTrackRankingCommandService.includeTrack(10L)).thenReturn(true);

        // when
        adminCommandService.includeRankingTrack(ADMIN_ID, 10L);

        // then
        assertThat(savedLog().getAction()).isEqualTo(AdminAction.RANKING_TRACK_INCLUDE);
    }

    @Test
    void 장르_매핑을_저장하고_매핑한_장르_이름을_활동_로그에_남긴다() {
        // given
        when(memberQueryService.findActiveGenres()).thenReturn(List.of(new GenreOption(3L, "R&B/소울")));

        // when
        adminCommandService.saveGenreMapping(ADMIN_ID, "R&B/Soul", 3L);

        // then
        verify(trackManagementCommandService).saveGenreMapping("R&B/Soul", 3L, ADMIN_ID);
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.GENRE_MAPPING_CHANGE);
        assertThat(log.getTargetType()).isEqualTo(AdminActionTargetType.GENRE_MAPPING);
        assertThat(log.getTargetId()).isEqualTo("R&B/Soul");
        assertThat(log.getSummary()).isEqualTo("장르 매핑: R&B/소울");
    }

    @Test
    void 매핑_안_함과_곡_장르_지정_해제는_장르_검증_없이_저장한다() {
        // when
        adminCommandService.saveGenreMapping(ADMIN_ID, "Spoken Word", null);

        // then
        verify(trackManagementCommandService).saveGenreMapping("Spoken Word", null, ADMIN_ID);
        assertThat(savedLog().getSummary()).isEqualTo("장르 매핑: 매핑 안 함");
        verify(memberQueryService, never()).findActiveGenres();
    }

    @Test
    void 선택지에_없는_장르는_저장하지_않고_400이다() {
        // given
        when(memberQueryService.findActiveGenres()).thenReturn(List.of(new GenreOption(3L, "R&B/소울")));

        // when & then
        assertThatThrownBy(() -> adminCommandService.overrideTrackGenre(ADMIN_ID, 10L, 99L))
                .isInstanceOfSatisfying(AdminException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AdminErrorCode.INVALID_GENRE));
        verifyNoInteractions(trackManagementCommandService, adminActionLogRepository);
    }

    @Test
    void 곡_장르_지정을_활동_로그에_남긴다() {
        // given
        when(memberQueryService.findActiveGenres()).thenReturn(List.of(new GenreOption(3L, "R&B/소울")));

        // when
        adminCommandService.overrideTrackGenre(ADMIN_ID, 10L, 3L);

        // then
        verify(trackManagementCommandService).overrideGenre(10L, 3L);
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.TRACK_GENRE_OVERRIDE);
        assertThat(log.getTargetId()).isEqualTo("10");
        assertThat(log.getSummary()).isEqualTo("곡 장르 지정: R&B/소울");
    }

    @Test
    void 영상을_교체하면_이전_영상과_함께_활동_로그에_남긴다() {
        // given
        when(trackManagementCommandService.changeYoutubeVideo(10L, "newVideo_01")).thenReturn("oldVideo_01");

        // when
        adminCommandService.changeTrackYoutubeVideo(ADMIN_ID, 10L, "newVideo_01");

        // then
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.TRACK_VIDEO_CHANGE);
        assertThat(log.getSummary()).isEqualTo("영상 교체: oldVideo_01 → newVideo_01");
    }

    @Test
    void 같은_영상_교체와_지울_캐시가_없는_초기화는_활동_로그에_남기지_않는다() {
        // given
        when(trackManagementCommandService.changeYoutubeVideo(10L, "sameVideo01")).thenReturn("sameVideo01");
        when(trackManagementCommandService.clearPlaybackFailure(10L)).thenReturn(false);

        // when
        adminCommandService.changeTrackYoutubeVideo(ADMIN_ID, 10L, "sameVideo01");
        adminCommandService.clearTrackPlaybackFailure(ADMIN_ID, 10L);

        // then
        verifyNoInteractions(adminActionLogRepository);
    }

    private PenaltyHistory savedHistory() {
        ArgumentCaptor<PenaltyHistory> captor = ArgumentCaptor.forClass(PenaltyHistory.class);
        verify(penaltyHistoryRepository).save(captor.capture());
        return captor.getValue();
    }

    private static Member memberWithId() {
        Member member = Member.builder().nickname("회원").build();
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
        return member;
    }

    @Test
    void 매거진_노출을_바꾸면_활동_로그에_남긴다() {
        // given
        when(magazineCommandService.updateVisible(3L, false)).thenReturn(true);

        // when
        adminCommandService.updateMagazineVisible(ADMIN_ID, 3L, false);

        // then
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.MAGAZINE_VISIBILITY);
        assertThat(log.getTargetType()).isEqualTo(AdminActionTargetType.MAGAZINE_POST);
        assertThat(log.getTargetId()).isEqualTo("3");
        assertThat(log.getSummary()).isEqualTo("매거진 숨김");
    }

    @Test
    void 매거진_노출이_그대로면_활동_로그에_남기지_않는다() {
        // given
        when(magazineCommandService.updateVisible(3L, true)).thenReturn(false);

        // when
        adminCommandService.updateMagazineVisible(ADMIN_ID, 3L, true);

        // then
        verifyNoInteractions(adminActionLogRepository);
    }

    @ParameterizedTest
    @CsvSource({"SUCCESS, 매거진 동기화 성공", "FAILED, 매거진 동기화 실패"})
    void 매거진_동기화_결과를_돌려주고_활동_로그에_남긴다(MagazineSyncStatus status, String summary) {
        // given
        MagazineOverview.Sync result = new MagazineOverview.Sync(Instant.parse("2026-12-19T01:00:00Z"), status);
        when(magazineCommandService.sync()).thenReturn(result);

        // when
        MagazineOverview.Sync returned = adminCommandService.syncMagazine(ADMIN_ID);

        // then
        assertThat(returned).isEqualTo(result);
        AdminActionLog log = savedLog();
        assertThat(log.getAction()).isEqualTo(AdminAction.MAGAZINE_SYNC);
        assertThat(log.getTargetType()).isEqualTo(AdminActionTargetType.MAGAZINE_POST);
        assertThat(log.getTargetId()).isEqualTo("instagram");
        assertThat(log.getSummary()).isEqualTo(summary);
    }

    private AdminActionLog savedLog() {
        ArgumentCaptor<AdminActionLog> captor = ArgumentCaptor.forClass(AdminActionLog.class);
        verify(adminActionLogRepository).save(captor.capture());
        return captor.getValue();
    }
}
