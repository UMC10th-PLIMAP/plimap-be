package com.example.plimap.domain.admin.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.admin.service.query.AdminQueryService;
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

    private void mockLoginAs(MemberRole role) {
        Member member = Member.builder().nickname("로그인회원").role(role).build();
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(member));
    }
}
