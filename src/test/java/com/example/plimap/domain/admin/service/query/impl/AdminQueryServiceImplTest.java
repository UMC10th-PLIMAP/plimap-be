package com.example.plimap.domain.admin.service.query.impl;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.entity.AdminActionLog;
import com.example.plimap.domain.admin.entity.PenaltyHistory;
import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.admin.enums.AdminActionTargetType;
import com.example.plimap.domain.admin.enums.PenaltySanction;
import com.example.plimap.domain.admin.enums.PenaltyTargetType;
import com.example.plimap.domain.admin.exception.AdminErrorCode;
import com.example.plimap.domain.admin.exception.AdminException;
import com.example.plimap.domain.admin.repository.PenaltyHistoryRepository;
import com.example.plimap.domain.admin.repository.query.AdminActionLogQueryRepository;
import com.example.plimap.domain.auth.dto.SocialAccountSummary;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import com.example.plimap.domain.auth.service.query.AuthQueryService;
import com.example.plimap.domain.home.service.query.MagazineQueryService;
import com.example.plimap.domain.home.service.query.WeeklyTrackRankingQueryService;
import com.example.plimap.domain.inquiry.dto.Pagination;
import com.example.plimap.domain.inquiry.entity.Inquiry;
import com.example.plimap.domain.inquiry.enums.InquiryCategory;
import com.example.plimap.domain.inquiry.service.query.InquiryQueryService;
import com.example.plimap.domain.member.dto.GenreOption;
import com.example.plimap.domain.member.dto.response.MemberResponse;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.exception.MemberErrorCode;
import com.example.plimap.domain.member.exception.MemberException;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.pin.dto.ReportedPinInfo;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.report.dto.ReceivedReportSummary;
import com.example.plimap.domain.report.dto.ReportReason;
import com.example.plimap.domain.track.dto.GenreMappingSummary;
import com.example.plimap.domain.track.dto.TrackManagementInfo;
import com.example.plimap.domain.track.service.query.TrackManagementQueryService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.domain.report.service.query.ReportQueryService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminQueryServiceImplTest {

    private final PinQueryService pinQueryService = mock(PinQueryService.class);
    private final MemberQueryService memberQueryService = mock(MemberQueryService.class);
    private final ReportQueryService reportQueryService = mock(ReportQueryService.class);
    private final AuthQueryService authQueryService = mock(AuthQueryService.class);
    private final InquiryQueryService inquiryQueryService = mock(InquiryQueryService.class);
    private final PenaltyHistoryRepository penaltyHistoryRepository = mock(PenaltyHistoryRepository.class);
    private final AdminActionLogQueryRepository adminActionLogQueryRepository = mock(AdminActionLogQueryRepository.class);
    // 2026-12-07 15:30 UTC = 2026-12-08 00:30 KST
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-07T15:30:00Z"), ZoneOffset.UTC);
    private final TrackManagementQueryService trackManagementQueryService = mock(TrackManagementQueryService.class);
    private final AdminQueryServiceImpl adminQueryService = new AdminQueryServiceImpl(
            pinQueryService, memberQueryService, reportQueryService, authQueryService, inquiryQueryService,
            mock(ProfileImageStorage.class), penaltyHistoryRepository, adminActionLogQueryRepository, clock,
            mock(WeeklyTrackRankingQueryService.class), mock(MagazineQueryService.class), trackManagementQueryService);

    @Test
    void 대시보드는_KST_기준_오늘_이번_달_최근_7일로_집계한다() {
        // given: 시계는 KST 2026-12-08 00:30
        when(pinQueryService.findReportedPins(eq(PinReportFilter.ALL), any())).thenReturn(pageOfTotal(5));
        when(pinQueryService.findReportedPins(eq(PinReportFilter.AUTO_HIDDEN), any())).thenReturn(pageOfTotal(1));
        when(memberQueryService.findReportedMembers(eq(PinReportFilter.ALL), any())).thenReturn(pageOfTotal(3));
        when(memberQueryService.findReportedMembers(eq(PinReportFilter.AUTO_HIDDEN), any())).thenReturn(pageOfTotal(0));
        when(memberQueryService.countRealMembersJoinedSince(Instant.EPOCH)).thenReturn(42L);
        when(memberQueryService.countRealMembersJoinedSince(Instant.parse("2026-12-07T15:00:00Z"))).thenReturn(2L);
        when(memberQueryService.countSuspendedRealMembers(clock.instant())).thenReturn(4L);
        Instant monthStart = Instant.parse("2026-11-30T15:00:00Z");
        Instant nextMonthStart = Instant.parse("2026-12-31T15:00:00Z");
        when(memberQueryService.countWithdrawals(WithdrawnBanReason.VOLUNTARY, monthStart, nextMonthStart)).thenReturn(6L);
        when(memberQueryService.countWithdrawals(WithdrawnBanReason.PENALTY, monthStart, nextMonthStart)).thenReturn(1L);
        when(pinQueryService.countRegisteredPinsByDay(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 8)))
                .thenReturn(Map.of(LocalDate.of(2026, 12, 3), 7L, LocalDate.of(2026, 12, 8), 2L));

        // when
        AdminResponse.Dashboard result = adminQueryService.getDashboard();

        // then
        assertThat(result.pendingReports()).isEqualTo(new AdminResponse.TargetCount(5, 3));
        assertThat(result.autoHidden()).isEqualTo(new AdminResponse.TargetCount(1, 0));
        assertThat(result.members()).isEqualTo(new AdminResponse.MemberCount(42, 2));
        assertThat(result.suspendedNow()).isEqualTo(4);
        assertThat(result.withdrawnThisMonth()).isEqualTo(new AdminResponse.WithdrawalCount(6, 1));
        assertThat(result.pins().today()).isEqualTo(2);
        assertThat(result.pins().daily()).extracting(AdminResponse.DailyCount::count)
                .containsExactly(0L, 7L, 0L, 0L, 0L, 0L, 2L);
        assertThat(result.pins().daily().get(0).date()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(result.generatedAt()).isEqualTo(clock.instant());
    }

    @Test
    void 장르_매핑을_정한_것과_정하지_않은_것으로_나누고_장르_이름을_붙인다() {
        // given
        when(memberQueryService.findActiveGenres()).thenReturn(List.of(new GenreOption(1L, "K-POP")));
        when(trackManagementQueryService.findGenreMappingSummaries()).thenReturn(List.of(
                new GenreMappingSummary("K-Pop", true, 1L, 5),
                new GenreMappingSummary("Children's Music", false, null, 3),
                new GenreMappingSummary("Spoken Word", true, null, 1)));

        // when
        AdminResponse.GenreMappings result = adminQueryService.getGenreMappings();

        // then
        assertThat(result.mappings()).containsExactly(
                new AdminResponse.GenreMappingItem("K-Pop", new GenreOption(1L, "K-POP"), 5),
                new AdminResponse.GenreMappingItem("Spoken Word", null, 1));
        assertThat(result.unmappedGenres()).containsExactly(new AdminResponse.UnmappedGenre("Children's Music", 3));
    }

    @Test
    void 곡_상세는_곡_단위_지정을_매핑보다_우선해_최종_장르로_보여준다() {
        // given
        when(memberQueryService.findActiveGenres())
                .thenReturn(List.of(new GenreOption(1L, "K-POP"), new GenreOption(2L, "힙합/랩")));
        when(trackManagementQueryService.getTrackInfo(10L)).thenReturn(new TrackManagementInfo(
                10L, "곡", "가수", null, null, "abcdefghijk", List.of(123L, 124L), "K-Pop", 1L, 2L, true));
        when(pinQueryService.countActivePinsByTrackId(10L)).thenReturn(7L);

        // when
        AdminResponse.TrackDetail result = adminQueryService.getTrackDetail(10L);

        // then
        assertThat(result.mappedGenre()).isEqualTo(new GenreOption(1L, "K-POP"));
        assertThat(result.genreOverride()).isEqualTo(new GenreOption(2L, "힙합/랩"));
        assertThat(result.resolvedGenre()).isEqualTo(new GenreOption(2L, "힙합/랩"));
        assertThat(result.playbackFailureCached()).isTrue();
        assertThat(result.pinCount()).isEqualTo(7);
        assertThat(result.itunesTrackIds()).containsExactly(123L, 124L);
    }

    @Test
    void 곡_상세의_최종_장르는_비활성화된_지정_장르를_건너뛰고_매핑_장르를_쓴다() {
        // given: 곡에 지정한 2번 장르가 비활성화됐다
        when(memberQueryService.findActiveGenres()).thenReturn(List.of(new GenreOption(1L, "K-POP")));
        when(trackManagementQueryService.getTrackInfo(10L)).thenReturn(new TrackManagementInfo(
                10L, "곡", "가수", null, null, "abcdefghijk", List.of(), "K-Pop", 1L, 2L, false));

        // when
        AdminResponse.TrackDetail result = adminQueryService.getTrackDetail(10L);

        // then: 지정 값은 그대로 보여주고, 최종 장르는 매핑 표를 따른다
        assertThat(result.genreOverride()).isEqualTo(new GenreOption(2L, null));
        assertThat(result.resolvedGenre()).isEqualTo(new GenreOption(1L, "K-POP"));
    }

    @Test
    void 곡_상세의_최종_장르는_지정과_매핑_장르가_모두_비활성이면_없다() {
        // given
        when(memberQueryService.findActiveGenres()).thenReturn(List.of(new GenreOption(3L, "팝")));
        when(trackManagementQueryService.getTrackInfo(10L)).thenReturn(new TrackManagementInfo(
                10L, "곡", "가수", null, null, "abcdefghijk", List.of(), "K-Pop", 1L, 2L, false));

        // when & then
        assertThat(adminQueryService.getTrackDetail(10L).resolvedGenre()).isNull();
    }

    private static <T> Page<T> pageOfTotal(long total) {
        return new PageImpl<>(List.of(), PageRequest.of(0, 1), total);
    }

    @Test
    void 활동_로그_기간을_생략하면_KST_오늘까지_최근_30일을_조회한다() {
        // given
        AdminActionLog log = AdminActionLog.create(
                900L, AdminAction.MEMBER_EMAIL_VIEW, AdminActionTargetType.MEMBER, 1L, 1L, "이메일 원문 열람", null, null);
        when(adminActionLogQueryRepository.searchLogs(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(log), PageRequest.of(0, 50), 1));
        when(memberQueryService.findNicknamesByIds(Set.of(900L))).thenReturn(Map.of(900L, "운영자"));

        // when
        AdminResponse.ActionLogPage result = adminQueryService.searchActionLogs(null, null, null, null, null, 1, 50);

        // then: KST 2026-11-09 00:00 ~ 2026-12-09 00:00(미포함)
        assertThat(result.from()).isEqualTo(LocalDate.of(2026, 11, 9));
        assertThat(result.to()).isEqualTo(LocalDate.of(2026, 12, 8));
        verify(adminActionLogQueryRepository).searchLogs(
                Instant.parse("2026-11-08T15:00:00Z"), Instant.parse("2026-12-08T15:00:00Z"),
                null, null, null, PageRequest.of(0, 50));
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).adminNickname()).isEqualTo("운영자");
        assertThat(result.items().get(0).summary()).isEqualTo("이메일 원문 열람");
    }

    @Test
    void 활동_로그_조회_기간이_1년을_넘거나_시작일이_종료일보다_늦으면_거부한다() {
        LocalDate to = LocalDate.of(2026, 12, 8);

        assertThatThrownBy(() -> adminQueryService.searchActionLogs(to.minusYears(1).minusDays(1), to, null, null, null, 1, 50))
                .isInstanceOfSatisfying(AdminException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(AdminErrorCode.INVALID_ACTION_LOG_PERIOD));
        assertThatThrownBy(() -> adminQueryService.searchActionLogs(to.plusDays(1), to, null, null, null, 1, 50))
                .isInstanceOf(AdminException.class);
        // 딱 1년은 허용한다.
        when(adminActionLogQueryRepository.searchLogs(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 50), 0));
        assertThat(adminQueryService.searchActionLogs(to.minusYears(1), to, null, null, null, 1, 50).total()).isZero();
    }

    @Test
    void 회원_상세에_마스킹_이메일_활동_수_벌점_이력_받은_신고_수를_담는다() {
        // given
        Member member = Member.builder().nickname("회원").status(MemberStatus.SUSPENDED).build();
        ReflectionTestUtils.setField(member, "id", 1L);
        ReflectionTestUtils.setField(member, "penaltyPoint", 2);
        when(memberQueryService.getMemberById(1L)).thenReturn(member);
        when(memberQueryService.getMyProfile(1L)).thenReturn(new MemberResponse.MyProfile(
                1L, "회원", null, "소개", "https://cdn/profile.png", 3, 4, null, 5, false, true, false,
                MemberStatus.SUSPENDED, null, null, null, 2, null));
        when(memberQueryService.findGenreNames(1L)).thenReturn(List.of("K-POP", "Hip-Hop/Rap"));
        when(authQueryService.findAccountsByMemberIds(List.of(1L)))
                .thenReturn(Map.of(1L, new SocialAccountSummary("hyerim@gmail.com", AuthProvider.KAKAO)));
        PenaltyHistory latest = PenaltyHistory.create(
                1L, PenaltyTargetType.PROFILE, 1L, 2, PenaltySanction.SUSPEND_3D, 900L, "홍보 계정");
        PenaltyHistory first = PenaltyHistory.create(
                1L, PenaltyTargetType.PIN, 10L, 1, PenaltySanction.SUSPEND_1D, 901L, null);
        when(penaltyHistoryRepository.findByMemberIdOrderByCreatedAtDescIdDesc(1L)).thenReturn(List.of(latest, first));
        // 901번 관리자는 계정이 지워져 닉네임이 없다.
        when(memberQueryService.findNicknamesByIds(Set.of(900L, 901L))).thenReturn(Map.of(900L, "운영자"));
        when(reportQueryService.summarizeReceivedReports(1L)).thenReturn(new ReceivedReportSummary(1, 2, 3, 4));

        // when
        AdminResponse.MemberDetailV2 result = adminQueryService.getMemberDetailV2(1L);

        // then
        assertThat(result.maskedEmail()).isEqualTo("hy***@gmail.com");
        assertThat(result.provider()).isEqualTo(AuthProvider.KAKAO);
        assertThat(result.profileImageUrl()).isEqualTo("https://cdn/profile.png");
        assertThat(result.genres()).containsExactly("K-POP", "Hip-Hop/Rap");
        assertThat(result.pinCount()).isEqualTo(5);
        assertThat(result.followerCount()).isEqualTo(3);
        assertThat(result.followingCount()).isEqualTo(4);
        assertThat(result.penaltyPoint()).isEqualTo(2);
        assertThat(result.penaltyHistory()).extracting(AdminResponse.PenaltyHistoryItem::sanction)
                .containsExactly(PenaltySanction.SUSPEND_3D, PenaltySanction.SUSPEND_1D);
        assertThat(result.penaltyHistory()).extracting(AdminResponse.PenaltyHistoryItem::adminNickname)
                .containsExactly("운영자", null);
        assertThat(result.penaltyHistory().get(0).memo()).isEqualTo("홍보 계정");
        assertThat(result.reportSummary().pin()).isEqualTo(new AdminResponse.ReportCount(1, 2));
        assertThat(result.reportSummary().profile()).isEqualTo(new AdminResponse.ReportCount(3, 4));
    }

    @Test
    void 이전_정책으로_탈퇴한_회원의_상세는_조회할_수_없다() {
        // given
        Member withdrawn = Member.builder().nickname("탈퇴회원").status(MemberStatus.WITHDRAWN).build();
        when(memberQueryService.getMemberById(1L)).thenReturn(withdrawn);

        // when & then
        assertThatThrownBy(() -> adminQueryService.getMemberDetailV2(1L))
                .isInstanceOfSatisfying(MemberException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    @Test
    void 신고_누적_핀_목록에_사유와_자동숨김_여부를_함께_담는다() {
        Instant now = Instant.now();
        ReportedPinInfo autoHiddenPin = new ReportedPinInfo(
                1L, "제목1", "가수1", "소개1", 0, "장소1", 10L, "작성자1", MemberStatus.ACTIVE, 2, 10, now);
        ReportedPinInfo belowThresholdPin = new ReportedPinInfo(
                2L, "제목2", "가수2", "소개2", 0, "장소2", 20L, "작성자2", MemberStatus.ACTIVE, 0, 3, now);
        Page<ReportedPinInfo> page = new PageImpl<>(List.of(autoHiddenPin, belowThresholdPin), PageRequest.of(0, 10), 2);
        when(pinQueryService.findReportedPins(eq(PinReportFilter.ALL), any(Pageable.class))).thenReturn(page);

        ReportReason reason = new ReportReason(100L, 1L, ReportCategory.OTHER, "상세", "신고자", now);
        when(reportQueryService.findReasonsByPinIds(List.of(1L, 2L)))
                .thenReturn(Map.of(1L, List.of(reason)));

        AdminResponse.ReportedPinPage result = adminQueryService.getReportedPins(PinReportFilter.ALL, 1, 10);

        assertThat(result.total()).isEqualTo(2);
        assertThat(result.items()).hasSize(2);

        AdminResponse.ReportedPinItem first = result.items().get(0);
        assertThat(first.pinId()).isEqualTo(1L);
        assertThat(first.pinTitle()).isEqualTo("제목1");
        assertThat(first.trackTitle()).isEqualTo("제목1");
        assertThat(first.artist()).isEqualTo("가수1");
        assertThat(first.comment()).isEqualTo("소개1");
        assertThat(first.authorPenaltyPoint()).isEqualTo(2);
        assertThat(first.autoHidden()).isTrue();
        assertThat(first.reasons()).hasSize(1);
        assertThat(first.reasons().get(0).reportId()).isEqualTo(100L);
        assertThat(first.reasons().get(0).reporterNickname()).isEqualTo("신고자");

        AdminResponse.ReportedPinItem second = result.items().get(1);
        assertThat(second.autoHidden()).isFalse();
        assertThat(second.reasons()).isEmpty();
    }

    @Test
    void 회원_목록을_페이지_정보와_함께_반환한다() {
        Member member = Member.builder().nickname("닉네임").build();
        ReflectionTestUtils.setField(member, "id", 1L);
        Page<Member> page = new PageImpl<>(List.of(member), PageRequest.of(0, 10), 1);
        when(memberQueryService.searchMembers(eq("검색어"), eq(MemberStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(page);

        AdminResponse.MemberPage result = adminQueryService.getMembers("검색어", MemberStatus.ACTIVE, 1, 10);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items()).extracting(AdminResponse.MemberSummary::id).containsExactly(1L);
    }

    @Test
    void 회원_상세에_이메일을_함께_담는다() {
        Member member = Member.builder().nickname("닉네임").build();
        ReflectionTestUtils.setField(member, "id", 1L);
        when(memberQueryService.getMemberById(1L)).thenReturn(member);
        when(authQueryService.findEmailByMemberId(1L)).thenReturn(Optional.of("a@example.com"));

        AdminResponse.MemberDetail result = adminQueryService.getMemberDetail(1L);

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.email()).isEqualTo("a@example.com");
    }

    @Test
    void 이메일이_없는_회원의_상세_조회시_email은_null이다() {
        Member member = Member.builder().nickname("닉네임").build();
        ReflectionTestUtils.setField(member, "id", 1L);
        when(memberQueryService.getMemberById(1L)).thenReturn(member);
        when(authQueryService.findEmailByMemberId(1L)).thenReturn(Optional.empty());

        AdminResponse.MemberDetail result = adminQueryService.getMemberDetail(1L);

        assertThat(result.email()).isNull();
    }

    @Test
    void 문의_목록을_커서_페이지_정보와_함께_반환한다() {
        Inquiry inquiry = Inquiry.create(null, InquiryCategory.OTHER, "제목", "내용", "guest@example.com");
        ReflectionTestUtils.setField(inquiry, "id", 1L);
        Pagination<Inquiry> page = Pagination.<Inquiry>builder()
                .data(List.of(inquiry))
                .nextCursor("next-cursor")
                .hasNext(true)
                .pageSize(10)
                .build();
        when(inquiryQueryService.getInquiries(InquiryCategory.OTHER, "cursor", 10)).thenReturn(page);

        AdminResponse.InquiryPage result = adminQueryService.getInquiries(InquiryCategory.OTHER, "cursor", 10);

        assertThat(result.nextCursor()).isEqualTo("next-cursor");
        assertThat(result.hasNext()).isTrue();
        assertThat(result.items()).extracting(AdminResponse.InquirySummary::id).containsExactly(1L);
        assertThat(result.items().get(0).memberId()).isNull();
    }

    @Test
    void 문의_상세를_반환한다() {
        Member member = Member.builder().nickname("작성자").build();
        ReflectionTestUtils.setField(member, "id", 5L);
        Inquiry inquiry = Inquiry.create(member, InquiryCategory.APP_BUG_OR_ERROR, "제목", "내용", "user@example.com");
        ReflectionTestUtils.setField(inquiry, "id", 1L);
        when(inquiryQueryService.getInquiry(1L)).thenReturn(inquiry);

        AdminResponse.InquiryDetail result = adminQueryService.getInquiryDetail(1L);

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.memberId()).isEqualTo(5L);
        assertThat(result.memberNickname()).isEqualTo("작성자");
        assertThat(result.content()).isEqualTo("내용");
    }
}
