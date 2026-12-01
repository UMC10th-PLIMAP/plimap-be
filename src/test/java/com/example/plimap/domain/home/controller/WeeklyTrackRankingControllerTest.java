package com.example.plimap.domain.home.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.plimap.domain.auth.service.command.impl.CustomOAuthService;
import com.example.plimap.domain.auth.service.command.impl.OAuthFailureHandler;
import com.example.plimap.domain.auth.service.command.impl.OAuthSuccessHandler;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.domain.home.service.query.WeeklyTrackRankingQueryService;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.global.apiPayload.exception.GlobalExceptionHandler;
import com.example.plimap.global.config.CorsConfig;
import com.example.plimap.global.config.SecurityConfig;
import com.example.plimap.global.security.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = WeeklyTrackRankingController.class)
@Import({SecurityConfig.class, CorsConfig.class, SecurityErrorResponseHandler.class,
        AuthCookieUtil.class, HttpCookieOAuth2AuthorizationRequestRepository.class,
        GlobalExceptionHandler.class})
@ActiveProfiles("test")
class WeeklyTrackRankingControllerTest {
    private static final String URL = "/api/v2/home/weekly-top-tracks";
    @Autowired private MockMvc mvc;
    @MockitoBean private WeeklyTrackRankingQueryService service;
    @MockitoBean private CustomOAuthService oauth;
    @MockitoBean private OAuthSuccessHandler successHandler;
    @MockitoBean private OAuthFailureHandler failureHandler;
    @MockitoBean private JwtUtil jwt;
    @MockitoBean private MemberRepository members;
    @MockitoBean private MemberCommandService memberCommands;
    @MockitoBean private TokenBlacklistService blacklist;

    @BeforeEach
    void auth() {
        when(jwt.isValid("valid-token")).thenReturn(true);
        when(jwt.isAccessToken("valid-token")).thenReturn(true);
        when(jwt.getJti("valid-token")).thenReturn("test-jti");
        when(jwt.getMemberId("valid-token")).thenReturn(1L);
        var member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        when(member.getRole()).thenReturn(MemberRole.USER);
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(members.findById(1L)).thenReturn(Optional.of(member));
    }

    @Test
    void 로그인_사용자가_위치없이_주간랭킹을_조회한다() throws Exception {
        when(service.getWeeklyTopTracks()).thenReturn(new HomeResponse.WeeklyTopTracks(LocalDate.of(2026, 11, 28),
                List.of(new HomeResponse.WeeklyTopTrack(1, "example1234", 60000, "LOVE ATTACK", "RESCENE",
                        null, 128L, null, 0L))));
        mvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("HOME_WEEKLY_TOP_TRACKS_SUCCESS"))
                .andExpect(jsonPath("$.result.baseDate").value("2026-11-28"))
                .andExpect(jsonPath("$.result.tracks[0].youtubeVideoId").value("example1234"))
                .andExpect(jsonPath("$.result.tracks[0].clipStartMs").value(60000))
                .andExpect(jsonPath("$.result.tracks[0].albumImageUrl").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.result.tracks[0].trackId").doesNotExist())
                .andExpect(jsonPath("$.result.tracks[0].itunesTrackId").doesNotExist())
                .andExpect(jsonPath("$.result.tracks[0].clipEndMs").doesNotExist());
        verify(service).getWeeklyTopTracks();
    }

    @Test
    void 스냅샷이_없으면_null_기준일과_빈_목록을_반환한다() throws Exception {
        when(service.getWeeklyTopTracks()).thenReturn(new HomeResponse.WeeklyTopTracks(null, List.of()));
        mvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.baseDate").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.result.tracks").isEmpty());
    }

    @Test
    void 인증되지_않으면_401을_반환한다() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
}
