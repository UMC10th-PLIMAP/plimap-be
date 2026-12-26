package com.example.plimap.domain.home.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.plimap.domain.home.exception.HomeErrorCode;
import com.example.plimap.domain.home.exception.HomeException;
import com.example.plimap.domain.auth.service.command.impl.CustomOAuthService;
import com.example.plimap.domain.auth.service.command.impl.OAuthFailureHandler;
import com.example.plimap.domain.auth.service.command.impl.OAuthSuccessHandler;
import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.domain.home.enums.MagazineSlot;
import com.example.plimap.domain.home.service.command.MagazineCommandService;
import com.example.plimap.domain.home.service.query.MagazineQueryService;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.global.apiPayload.exception.GlobalExceptionHandler;
import com.example.plimap.global.config.CorsConfig;
import com.example.plimap.global.config.SecurityConfig;
import com.example.plimap.global.security.*;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = MagazineController.class)
@Import({SecurityConfig.class, CorsConfig.class, SecurityErrorResponseHandler.class,
        AuthCookieUtil.class, HttpCookieOAuth2AuthorizationRequestRepository.class,
        GlobalExceptionHandler.class})
@ActiveProfiles("test")
class MagazineControllerTest {
    private static final String URL = "/api/v2/home/magazine";
    @Autowired private MockMvc mvc;
    @MockitoBean private MagazineQueryService service;
    @MockitoBean private MagazineCommandService commands;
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
    void 로그인_사용자가_홈_매거진을_조회한다() throws Exception {
        when(service.getHomeMagazine(null)).thenReturn(new HomeResponse.Magazine(List.of(
                new HomeResponse.MagazinePost(7L, MagazineSlot.NEW, "겨울 플레이리스트", "https://cdn.test/1.jpg",
                        List.of("https://cdn.test/1.jpg", "https://cdn.test/2.jpg"),
                        "https://www.instagram.com/p/abc/", Instant.parse("2026-12-17T01:00:00Z")))));
        mvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("HOME_MAGAZINE_FETCHED_SUCCESS"))
                .andExpect(jsonPath("$.result.posts[0].curationId").value(7))
                .andExpect(jsonPath("$.result.posts[0].slot").value("NEW"))
                .andExpect(jsonPath("$.result.posts[0].imageUrls.length()").value(2))
                .andExpect(jsonPath("$.result.posts[0].permalink").value("https://www.instagram.com/p/abc/"))
                .andExpect(jsonPath("$.result.posts[0].visible").doesNotExist());
    }

    @Test
    void 노출_게시물이_없으면_빈_목록을_반환한다() throws Exception {
        when(service.getHomeMagazine(null)).thenReturn(new HomeResponse.Magazine(List.of()));
        mvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.posts").isEmpty());
    }

    @Test
    void 오늘의_STORY를_확정한_뒤_직전_PICK을_제외_대상으로_전달한다() throws Exception {
        when(service.getHomeMagazine(7L)).thenReturn(new HomeResponse.Magazine(List.of()));
        mvc.perform(get(URL).param("excludeCurationId", "7").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk());
        InOrder inOrder = inOrder(commands, service);
        inOrder.verify(commands).confirmTodayStory();
        inOrder.verify(service).getHomeMagazine(7L);
    }

    @Test
    void 매거진_게시물_상세를_조회한다() throws Exception {
        when(service.getHomeMagazineDetail(7L)).thenReturn(new MagazineDetail(7L,
                Instant.parse("2026-12-17T01:00:00Z"), "겨울 플레이리스트", "첫 줄\n둘째 줄",
                List.of("https://storage.test/1.jpg", "https://storage.test/2.jpg"), List.of("플리맵", "plimap"),
                "https://www.instagram.com/p/abc/"));
        mvc.perform(get(URL + "/7").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("HOME_MAGAZINE_DETAIL_FETCHED_SUCCESS"))
                .andExpect(jsonPath("$.result.postedAt").value("2026-12-17T01:00:00Z"))
                .andExpect(jsonPath("$.result.body").value("첫 줄\n둘째 줄"))
                .andExpect(jsonPath("$.result.imageUrls[1]").value("https://storage.test/2.jpg"))
                .andExpect(jsonPath("$.result.hashtags[0]").value("플리맵"));
    }

    @Test
    void 홈에_없는_게시물_상세는_404를_반환한다() throws Exception {
        when(service.getHomeMagazineDetail(7L)).thenThrow(new HomeException(HomeErrorCode.MAGAZINE_POST_NOT_FOUND));
        mvc.perform(get(URL + "/7").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isNotFound());
    }

    @Test
    void 제외할_ID가_숫자가_아니면_400을_반환한다() throws Exception {
        mvc.perform(get(URL).param("excludeCurationId", "abc").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void 인증되지_않으면_401을_반환한다() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
}
