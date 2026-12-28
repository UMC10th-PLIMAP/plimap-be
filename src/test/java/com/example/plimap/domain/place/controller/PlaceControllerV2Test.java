package com.example.plimap.domain.place.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.plimap.domain.auth.service.command.impl.CustomOAuthService;
import com.example.plimap.domain.auth.service.command.impl.OAuthFailureHandler;
import com.example.plimap.domain.auth.service.command.impl.OAuthSuccessHandler;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.place.dto.response.HotPlaceResponse;
import com.example.plimap.domain.place.enums.HotPlaceSort;
import com.example.plimap.domain.place.enums.PopularPlaceScopeLevel;
import com.example.plimap.domain.place.exception.PlaceErrorCode;
import com.example.plimap.domain.place.exception.PlaceException;
import com.example.plimap.domain.place.service.query.impl.HotPlaceQueryService;
import com.example.plimap.global.apiPayload.exception.GlobalExceptionHandler;
import com.example.plimap.global.config.CorsConfig;
import com.example.plimap.global.config.SecurityConfig;
import com.example.plimap.global.security.AuthCookieUtil;
import com.example.plimap.global.security.HttpCookieOAuth2AuthorizationRequestRepository;
import com.example.plimap.global.security.JwtUtil;
import com.example.plimap.global.security.SecurityErrorResponseHandler;
import com.example.plimap.global.security.TokenBlacklistService;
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

@WebMvcTest(controllers = PlaceControllerV2.class)
@Import({SecurityConfig.class, CorsConfig.class, SecurityErrorResponseHandler.class,
        AuthCookieUtil.class, HttpCookieOAuth2AuthorizationRequestRepository.class,
        GlobalExceptionHandler.class})
@ActiveProfiles("test")
class PlaceControllerV2Test {

    private static final String ENDPOINT = "/api/v2/places/popular";
    private static final String TOKEN = "valid-access-token";

    @Autowired private MockMvc mvc;
    @MockitoBean private HotPlaceQueryService service;
    @MockitoBean private CustomOAuthService customOAuthService;
    @MockitoBean private OAuthSuccessHandler oAuthSuccessHandler;
    @MockitoBean private OAuthFailureHandler oAuthFailureHandler;
    @MockitoBean private JwtUtil jwtUtil;
    @MockitoBean private MemberRepository memberRepository;
    @MockitoBean private MemberCommandService memberCommandService;
    @MockitoBean private TokenBlacklistService tokenBlacklistService;

    @BeforeEach
    void setUp() {
        when(jwtUtil.isValid(TOKEN)).thenReturn(true);
        when(jwtUtil.isAccessToken(TOKEN)).thenReturn(true);
        when(jwtUtil.getJti(TOKEN)).thenReturn("test-jti");
        when(tokenBlacklistService.isBlacklisted("test-jti")).thenReturn(false);
        when(jwtUtil.getMemberId(TOKEN)).thenReturn(1L);
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(1L);
        when(member.getRole()).thenReturn(MemberRole.USER);
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
    }

    @Test
    void 기본_정렬은_popular이고_v2_응답을_반환한다() throws Exception {
        when(service.getHotPlaces(1L, HotPlaceSort.POPULAR, 37.5283, 126.9326))
                .thenReturn(new HotPlaceResponse.ListResult(PopularPlaceScopeLevel.REGION3,
                        "역삼1동", List.of(new HotPlaceResponse.Item(2L, "장소", "cover", "comment"))));

        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .param("latitude", "37.5283").param("longitude", "126.9326"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PLACE_HOT_LIST_SUCCESS"))
                .andExpect(jsonPath("$.result.scopeLevel").value("REGION3"))
                .andExpect(jsonPath("$.result.scopeName").value("역삼1동"))
                .andExpect(jsonPath("$.result.places[0].placeId").value(2))
                .andExpect(jsonPath("$.result.places[0].placeName").value("장소"))
                .andExpect(jsonPath("$.result.places[0].albumImageUrl").value("cover"))
                .andExpect(jsonPath("$.result.places[0].representativeComment").value("comment"))
                .andExpect(jsonPath("$.result.places[0].activePinCount").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result.places[0].distanceMeters").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result.places[0].latestPinAt").doesNotHaveJsonPath());
    }

    @Test
    void latest_정렬을_전달한다() throws Exception {
        when(service.getHotPlaces(1L, HotPlaceSort.LATEST, 37.5283, 126.9326))
                .thenReturn(new HotPlaceResponse.ListResult(PopularPlaceScopeLevel.GLOBAL,
                        "전국", List.of()));

        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .param("sort", "latest").param("latitude", "37.5283")
                        .param("longitude", "126.9326"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.scopeLevel").value("GLOBAL"));
    }

    @Test
    void 잘못된_sort와_좌표는_400이다() throws Exception {
        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .param("sort", "").param("latitude", "37")
                        .param("longitude", "127"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .param("sort", "other").param("latitude", "37")
                        .param("longitude", "127"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .param("latitude", "91").param("longitude", "127"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .param("longitude", "127"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void 미인증_요청은_401이다() throws Exception {
        mvc.perform(get(ENDPOINT).param("latitude", "37").param("longitude", "127"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void 카카오_오류_상태를_전파한다() throws Exception {
        when(service.getHotPlaces(1L, HotPlaceSort.POPULAR, 37.5283, 126.9326))
                .thenThrow(new PlaceException(PlaceErrorCode.PLACE_EXTERNAL_API_ERROR));
        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .param("latitude", "37.5283").param("longitude", "126.9326"))
                .andExpect(status().isBadGateway());
    }
}
