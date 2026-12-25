package com.example.plimap.domain.admin.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.admin.enums.AdminActionTargetType;
import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.admin.service.query.AdminQueryService;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.enums.MagazineSlot;
import com.example.plimap.domain.home.enums.MagazineSyncStatus;
import com.example.plimap.domain.auth.service.command.impl.CustomOAuthService;
import com.example.plimap.domain.auth.service.command.impl.OAuthFailureHandler;
import com.example.plimap.domain.auth.service.command.impl.OAuthSuccessHandler;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.global.apiPayload.exception.GlobalExceptionHandler;
import com.example.plimap.global.config.CorsConfig;
import com.example.plimap.global.config.SecurityConfig;
import com.example.plimap.global.security.HttpCookieOAuth2AuthorizationRequestRepository;
import com.example.plimap.global.security.JwtUtil;
import com.example.plimap.global.security.SecurityErrorResponseHandler;
import com.example.plimap.global.security.TokenBlacklistService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AdminControllerV2.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        SecurityErrorResponseHandler.class,
        GlobalExceptionHandler.class
})
@ActiveProfiles("test")
class AdminControllerV2Test {

    private static final String ACCESS_TOKEN = "valid-access-token";
    private static final Long MEMBER_ID = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private CustomOAuthService customOAuthService;

    @MockitoBean
    private OAuthSuccessHandler oAuthSuccessHandler;

    @MockitoBean
    private OAuthFailureHandler oAuthFailureHandler;

    @MockitoBean
    private MemberRepository memberRepository;

    @MockitoBean
    private MemberCommandService memberCommandService;

    @MockitoBean
    private AdminQueryService adminQueryService;

    @MockitoBean
    private AdminCommandService adminCommandService;

    @MockitoBean
    private TokenBlacklistService tokenBlacklistService;

    @MockitoBean
    private HttpCookieOAuth2AuthorizationRequestRepository httpCookieOAuth2AuthorizationRequestRepository;

    @BeforeEach
    void setUp() {
        when(jwtUtil.isValid(ACCESS_TOKEN)).thenReturn(true);
        when(jwtUtil.isAccessToken(ACCESS_TOKEN)).thenReturn(true);
        when(jwtUtil.getJti(ACCESS_TOKEN)).thenReturn("test-jti");
        when(tokenBlacklistService.isBlacklisted("test-jti")).thenReturn(false);
        when(jwtUtil.getMemberId(ACCESS_TOKEN)).thenReturn(MEMBER_ID);
    }

    @Test
    void 신고된_프로필_목록_조회에_성공하면_200을_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        AdminResponse.ReportReasonItem reason = new AdminResponse.ReportReasonItem(
                100L, ReportCategory.ABUSE_OR_HATE_SPEECH, null, "신고자", Instant.now());
        AdminResponse.ReportedMemberItem item = new AdminResponse.ReportedMemberItem(
                2L, "신고된회원", "https://cdn.test/profile.png", "자기소개", MemberStatus.ACTIVE, 1, 12, true,
                List.of(reason));
        when(adminQueryService.getReportedMembers(PinReportFilter.ALL, 1, 20))
                .thenReturn(new AdminResponse.ReportedMemberPage(List.of(item), 1, 1, 20));

        // when & then
        mockMvc.perform(get("/api/v2/admin/members/reports")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_REPORTED_MEMBERS_FETCHED_SUCCESS"))
                .andExpect(jsonPath("$.result.total").value(1))
                .andExpect(jsonPath("$.result.pageSize").value(20))
                .andExpect(jsonPath("$.result.items[0].memberId").value(2))
                .andExpect(jsonPath("$.result.items[0].bio").value("자기소개"))
                .andExpect(jsonPath("$.result.items[0].penaltyPoint").value(1))
                .andExpect(jsonPath("$.result.items[0].autoHidden").value(true))
                .andExpect(jsonPath("$.result.items[0].reasons[0].reporterNickname").value("신고자"));
    }

    @Test
    void 신고된_프로필_목록의_page가_1보다_작으면_400을_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(get("/api/v2/admin/members/reports")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .param("page", "0"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminQueryService);
    }

    @Test
    void 일반_회원이_v2_관리자_API를_호출하면_403을_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.USER);

        // when & then
        mockMvc.perform(get("/api/v2/admin/members/reports")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isForbidden());
        verifyNoInteractions(adminQueryService);
    }

    @Test
    void 핀_신고를_벌점으로_처리하면_처리_후_작성자_상태를_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        Instant suspendedUntil = Instant.parse("2026-12-10T00:00:00Z");
        when(adminCommandService.processPinReport(MEMBER_ID, 10L, true, ReportCategory.ABUSE_OR_HATE_SPEECH, null, "욕설"))
                .thenReturn(new AdminResponse.PinReportResult(2, MemberStatus.SUSPENDED, suspendedUntil));

        // when & then
        mockMvc.perform(post("/api/v2/admin/pins/10/penalty")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grantPenalty\": true, \"category\": \"ABUSE_OR_HATE_SPEECH\", \"memo\": \"욕설\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_PIN_REPORT_PROCESSED_SUCCESS"))
                .andExpect(jsonPath("$.result.authorPenaltyPoint").value(2))
                .andExpect(jsonPath("$.result.authorStatus").value("SUSPENDED"))
                .andExpect(jsonPath("$.result.suspendedUntil").value("2026-12-10T00:00:00Z"));
    }

    @Test
    void 벌점인데_사유_카테고리가_없으면_400을_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(post("/api/v2/admin/pins/10/penalty")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grantPenalty\": true}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminCommandService);
    }

    @Test
    void 기타_사유인데_상세_내용이_없으면_400을_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(post("/api/v2/admin/members/2/penalty")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grantPenalty\": true, \"category\": \"OTHER\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminCommandService);
    }

    @Test
    void 처리_메모가_200자를_넘으면_400을_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        String memo = "가".repeat(201);

        // when & then
        mockMvc.perform(post("/api/v2/admin/members/2/penalty")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grantPenalty\": false, \"memo\": \"" + memo + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminCommandService);
    }

    @Test
    void 프로필_신고를_문제없음으로_처리하면_result는_null이다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(post("/api/v2/admin/members/2/penalty")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grantPenalty\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_PROFILE_REPORT_PROCESSED_SUCCESS"))
                .andExpect(jsonPath("$.result").doesNotExist());
        verify(adminCommandService).processProfileReport(MEMBER_ID, 2L, false, null, null, null);
    }

    @Test
    void 회원_목록은_필터를_서비스에_넘기고_마스킹된_이메일을_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        AdminResponse.MemberListItem item = new AdminResponse.MemberListItem(
                2L, "회원", "hy***@gmail.com", AuthProvider.GOOGLE, MemberStatus.SUSPENDED, 1,
                Instant.parse("2026-12-10T00:00:00Z"), Instant.parse("2026-11-01T00:00:00Z"), true);
        when(adminQueryService.searchMembers("hy", MemberStatus.SUSPENDED, AuthProvider.GOOGLE, true, 1, 20))
                .thenReturn(new AdminResponse.MemberListPage(List.of(item), 1, 1, 20));

        // when & then
        mockMvc.perform(get("/api/v2/admin/members")
                        .param("query", "hy")
                        .param("status", "SUSPENDED")
                        .param("provider", "GOOGLE")
                        .param("includeInternal", "true")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_MEMBERS_FETCHED_SUCCESS"))
                .andExpect(jsonPath("$.result.items[0].maskedEmail").value("hy***@gmail.com"))
                .andExpect(jsonPath("$.result.items[0].provider").value("GOOGLE"))
                .andExpect(jsonPath("$.result.items[0].isInternal").value(true));
    }

    @Test
    void 회원_목록_필터를_생략하면_내부_계정_제외와_20개가_기본이다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        when(adminQueryService.searchMembers(null, null, null, false, 1, 20))
                .thenReturn(new AdminResponse.MemberListPage(List.of(), 0, 1, 20));

        // when & then
        mockMvc.perform(get("/api/v2/admin/members")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.total").value(0));
        verify(adminQueryService).searchMembers(null, null, null, false, 1, 20);
    }

    @Test
    void 내부_계정_변경_요청에_isInternal이_없으면_400을_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(patch("/api/v2/admin/members/2/internal")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminCommandService);
    }

    @Test
    void 내부_계정을_지정하면_변경_결과를_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        when(adminCommandService.changeMemberInternal(MEMBER_ID, 2L, true))
                .thenReturn(new AdminResponse.MemberInternal(2L, true));

        // when & then
        mockMvc.perform(patch("/api/v2/admin/members/2/internal")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isInternal\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_MEMBER_INTERNAL_CHANGED_SUCCESS"))
                .andExpect(jsonPath("$.result.memberId").value(2))
                .andExpect(jsonPath("$.result.isInternal").value(true));
    }

    @Test
    void 이메일_원문_조회는_요청한_관리자_ID로_서비스를_호출한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        when(adminCommandService.viewMemberEmail(MEMBER_ID, 2L))
                .thenReturn(new AdminResponse.MemberEmail("hyerim@gmail.com"));

        // when & then
        mockMvc.perform(get("/api/v2/admin/members/2/email")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_MEMBER_EMAIL_FETCHED_SUCCESS"))
                .andExpect(jsonPath("$.result.email").value("hyerim@gmail.com"));
    }

    @Test
    void 관리자는_회원_상세를_조회한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        when(adminQueryService.getMemberDetailV2(2L)).thenReturn(new AdminResponse.MemberDetailV2(
                2L, "회원", null, null, List.of("K-POP"), "hy***@gmail.com", AuthProvider.KAKAO, null, null, true,
                1, 2, 3, MemberStatus.ACTIVE, 0, null, List.of(),
                new AdminResponse.ReceivedReports(new AdminResponse.ReportCount(1, 0), new AdminResponse.ReportCount(0, 2))));

        // when & then
        mockMvc.perform(get("/api/v2/admin/members/2")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_MEMBER_DETAIL_FETCHED_SUCCESS"))
                .andExpect(jsonPath("$.result.maskedEmail").value("hy***@gmail.com"))
                .andExpect(jsonPath("$.result.isInternal").value(true))
                .andExpect(jsonPath("$.result.reportSummary.pin.pending").value(1))
                .andExpect(jsonPath("$.result.reportSummary.profile.resolved").value(2));
    }

    @Test
    void 관리자는_활동_로그를_필터로_조회한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        when(adminQueryService.searchActionLogs(
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), 900L, AdminAction.PIN_PENALTY, 2L, 1, 50))
                .thenReturn(new AdminResponse.ActionLogPage(List.of(new AdminResponse.ActionLogItem(
                        1L, null, 900L, "운영자", AdminAction.PIN_PENALTY, AdminActionTargetType.PIN, "10", 2L,
                        "벌점 1점 · 1일 정지", "메모")), 1, 1, 50, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)));

        // when & then
        mockMvc.perform(get("/api/v2/admin/action-logs")
                        .param("from", "2026-11-01")
                        .param("to", "2026-11-30")
                        .param("adminId", "900")
                        .param("action", "PIN_PENALTY")
                        .param("targetMemberId", "2")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_ACTION_LOGS_FETCHED_SUCCESS"))
                .andExpect(jsonPath("$.result.items[0].adminNickname").value("운영자"))
                .andExpect(jsonPath("$.result.items[0].targetId").value("10"))
                .andExpect(jsonPath("$.result.from").value("2026-11-01"));
    }

    @Test
    void 활동_로그_페이지_크기가_범위를_벗어나면_400을_반환한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(get("/api/v2/admin/action-logs")
                        .param("pageSize", "101")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminQueryService);
    }

    @Test
    void 관리자는_본문_없이_곡을_랭킹에서_제외한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(put("/api/v2/admin/home/weekly-top-tracks/excluded/10")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_RANKING_TRACK_EXCLUDED_SUCCESS"));
        verify(adminCommandService).excludeRankingTrack(MEMBER_ID, 10L, null);
    }

    @Test
    void 랭킹_제외_사유가_200자를_넘으면_400이다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(put("/api/v2/admin/home/weekly-top-tracks/excluded/10")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + "가".repeat(201) + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminCommandService);
    }

    @Test
    void 관리자는_곡의_랭킹_제외를_해제한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(delete("/api/v2/admin/home/weekly-top-tracks/excluded/10")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_RANKING_TRACK_INCLUDED_SUCCESS"));
        verify(adminCommandService).includeRankingTrack(MEMBER_ID, 10L);
    }

    @Test
    void 관리자는_매거진_게시물과_동기화_상태를_조회한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        when(adminQueryService.getMagazine()).thenReturn(new MagazineOverview(
                List.of(new MagazineOverview.Post(3L, "https://cdn.test/1.jpg", null,
                        Instant.parse("2026-12-17T01:00:00Z"), MagazineSlot.NEW, true, false,
                        "https://www.instagram.com/p/abc/")),
                new MagazineOverview.Sync(Instant.parse("2026-12-17T02:00:00Z"), MagazineSyncStatus.FAILED)));

        // when & then
        mockMvc.perform(get("/api/v2/admin/home/magazine")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_MAGAZINE_FETCHED_SUCCESS"))
                .andExpect(jsonPath("$.result.posts[0].id").value(3))
                .andExpect(jsonPath("$.result.posts[0].slot").value("NEW"))
                .andExpect(jsonPath("$.result.posts[0].captionValid").value(false))
                .andExpect(jsonPath("$.result.sync.status").value("FAILED"));
    }

    @Test
    void 관리자는_매거진_게시물_상세를_조회한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        when(adminQueryService.getMagazineDetail(3L)).thenReturn(new MagazineDetail(3L,
                Instant.parse("2026-12-17T01:00:00Z"), "타이틀", "본문", List.of("https://storage.test/1.jpg"),
                List.of("플리맵"), "https://www.instagram.com/p/abc/"));

        // when & then
        mockMvc.perform(get("/api/v2/admin/home/magazine/3")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_MAGAZINE_DETAIL_FETCHED_SUCCESS"))
                .andExpect(jsonPath("$.result.body").value("본문"))
                .andExpect(jsonPath("$.result.hashtags[0]").value("플리맵"));
    }

    @Test
    void 관리자는_매거진_노출을_바꾼다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(patch("/api/v2/admin/home/magazine/3")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visible\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_MAGAZINE_VISIBILITY_CHANGED_SUCCESS"));
        verify(adminCommandService).updateMagazineVisible(MEMBER_ID, 3L, false);
    }

    @Test
    void 매거진_노출_변경에_visible이_없으면_400이다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(patch("/api/v2/admin/home/magazine/3")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminCommandService);
    }

    @Test
    void 매거진_수동_동기화는_이번_실행_결과와_현재_목록을_돌려준다() throws Exception {
        // given: 그사이 다른 동기화가 성공을 기록해도 이번 실행이 실패면 FAILED다.
        mockLoginAs(MemberRole.ADMIN);
        when(adminCommandService.syncMagazine(MEMBER_ID)).thenReturn(
                new MagazineOverview.Sync(Instant.parse("2026-12-17T01:00:00Z"), MagazineSyncStatus.FAILED));
        when(adminQueryService.getMagazine()).thenReturn(new MagazineOverview(List.of(),
                new MagazineOverview.Sync(Instant.parse("2026-12-17T02:00:00Z"), MagazineSyncStatus.SUCCESS)));

        // when & then
        mockMvc.perform(post("/api/v2/admin/home/magazine/sync")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_MAGAZINE_SYNCED_SUCCESS"))
                .andExpect(jsonPath("$.result.sync.status").value("FAILED"))
                .andExpect(jsonPath("$.result.sync.lastSyncedAt").value("2026-12-17T01:00:00Z"));
    }

    @Test
    void 일반_회원은_매거진_관리_API를_쓸_수_없다() throws Exception {
        // given
        mockLoginAs(MemberRole.USER);

        // when & then
        mockMvc.perform(post("/api/v2/admin/home/magazine/sync")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isForbidden());
        verifyNoInteractions(adminCommandService);
    }

    @Test
    void 장르_매핑_저장은_본문의_iTunes_장르를_그대로_넘긴다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(put("/api/v2/admin/genre-mappings")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itunesGenre\":\"R&B/Soul\",\"genreId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_GENRE_MAPPING_SAVED_SUCCESS"));
        verify(adminCommandService).saveGenreMapping(MEMBER_ID, "R&B/Soul", null);
    }

    @Test
    void iTunes_장르가_비어_있으면_400이다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(put("/api/v2/admin/genre-mappings")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itunesGenre\":\" \",\"genreId\":1}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminCommandService);
    }

    @Test
    void genreId_필드를_빠뜨리면_매핑과_곡_장르_지정_모두_400이다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then: 누락은 '매핑 안 함'·'지정 해제'로 덮지 않는다
        mockMvc.perform(put("/api/v2/admin/genre-mappings")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itunesGenre\":\"R&B/Soul\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v2/admin/tracks/10/genre")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminCommandService);
    }

    @Test
    void 장르_매핑은_장르_ID를_그대로_넘긴다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(put("/api/v2/admin/genre-mappings")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itunesGenre\":\"Pop\",\"genreId\":3}"))
                .andExpect(status().isOk());
        verify(adminCommandService).saveGenreMapping(MEMBER_ID, "Pop", 3L);
    }

    @Test
    void 관리자는_곡_장르_지정을_해제한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(put("/api/v2/admin/tracks/10/genre")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"genreId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_TRACK_GENRE_OVERRIDDEN_SUCCESS"));
        verify(adminCommandService).overrideTrackGenre(MEMBER_ID, 10L, null);
    }

    @Test
    void 영상_ID가_11자_형식이_아니면_400이다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(put("/api/v2/admin/tracks/10/youtube-video")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"youtubeVideoId\":\"https://youtu.be/x\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminCommandService);
    }

    @Test
    void 관리자는_곡_영상을_교체하고_재생_실패_캐시를_초기화한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);

        // when & then
        mockMvc.perform(put("/api/v2/admin/tracks/10/youtube-video")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"youtubeVideoId\":\"dQw4w9WgXcQ\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_TRACK_VIDEO_CHANGED_SUCCESS"));
        mockMvc.perform(delete("/api/v2/admin/tracks/10/playback-failure")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_TRACK_PLAYBACK_FAILURE_CLEARED_SUCCESS"));
        verify(adminCommandService).changeTrackYoutubeVideo(MEMBER_ID, 10L, "dQw4w9WgXcQ");
        verify(adminCommandService).clearTrackPlaybackFailure(MEMBER_ID, 10L);
    }

    @Test
    void 관리자는_대시보드를_조회한다() throws Exception {
        // given
        mockLoginAs(MemberRole.ADMIN);
        when(adminQueryService.getDashboard()).thenReturn(new AdminResponse.Dashboard(
                new AdminResponse.TargetCount(5, 3), new AdminResponse.TargetCount(1, 0),
                new AdminResponse.MemberCount(42, 2),
                new AdminResponse.PinActivity(2, List.of(new AdminResponse.DailyCount(LocalDate.of(2026, 12, 8), 2))),
                4, new AdminResponse.WithdrawalCount(6, 1), null));

        // when & then
        mockMvc.perform(get("/api/v2/admin/dashboard")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_DASHBOARD_FETCHED_SUCCESS"))
                .andExpect(jsonPath("$.result.pendingReports.pin").value(5))
                .andExpect(jsonPath("$.result.members.total").value(42))
                .andExpect(jsonPath("$.result.pins.daily[0].date").value("2026-12-08"))
                .andExpect(jsonPath("$.result.withdrawnThisMonth.voluntary").value(6));
    }

    @Test
    void 일반_회원은_회원_목록을_조회할_수_없다() throws Exception {
        // given
        mockLoginAs(MemberRole.USER);

        // when & then
        mockMvc.perform(get("/api/v2/admin/members")
                        .header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(status().isForbidden());
        verifyNoInteractions(adminQueryService);
    }

    private void mockLoginAs(MemberRole role) {
        Member member = Member.builder().nickname("로그인회원").role(role).build();
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(member));
    }
}
