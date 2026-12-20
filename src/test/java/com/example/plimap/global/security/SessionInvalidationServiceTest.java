package com.example.plimap.global.security;

import com.example.plimap.domain.notification.service.command.FcmSessionCommandService;
import java.time.Instant;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SessionInvalidationServiceTest {

    private static final String JTI = "jti-1";
    private static final Long MEMBER_ID = 1L;

    private final TokenBlacklistService tokenBlacklistService = mock(TokenBlacklistService.class);
    private final RefreshTokenService refreshTokenService = mock(RefreshTokenService.class);
    private final AuthCookieUtil authCookieUtil = mock(AuthCookieUtil.class);
    private final FcmSessionCommandService fcmSessions = mock(FcmSessionCommandService.class);

    private final SessionInvalidationService sessionInvalidationService =
            new SessionInvalidationService(tokenBlacklistService, refreshTokenService, authCookieUtil, fcmSessions);

    @Test
    void 리프레시_삭제가_실패하면_푸시_세션은_폐기된_채로_로그아웃을_재시도한다() {
        UUID sessionId = UUID.randomUUID();
        doThrow(new IllegalStateException("Redis unavailable")).doNothing()
                .when(refreshTokenService).deleteSession(MEMBER_ID, sessionId);
        var request = new MockHttpServletRequest();
        setIdentity(request, sessionId, Instant.now().plusSeconds(3600));
        var response = new MockHttpServletResponse();

        assertThatThrownBy(() -> sessionInvalidationService.invalidate(request, response))
                .isInstanceOf(IllegalStateException.class);
        verify(tokenBlacklistService, never()).blacklist(any(), any());
        sessionInvalidationService.invalidate(request, response);

        var order = inOrder(fcmSessions, refreshTokenService, tokenBlacklistService);
        order.verify(fcmSessions).revoke(MEMBER_ID, sessionId);
        order.verify(refreshTokenService).deleteSession(MEMBER_ID, sessionId);
        order.verify(fcmSessions).revoke(MEMBER_ID, sessionId);
        order.verify(refreshTokenService).deleteSession(MEMBER_ID, sessionId);
        order.verify(tokenBlacklistService).blacklist(org.mockito.ArgumentMatchers.eq(JTI), any(Duration.class));
    }

    @Test
    void DB_폐기에_실패하면_인증을_무효화하지_않는다() {
        UUID sessionId = UUID.randomUUID();
        doThrow(new IllegalStateException("DB unavailable")).when(fcmSessions).revoke(MEMBER_ID, sessionId);
        var request = new MockHttpServletRequest();
        setIdentity(request, sessionId, Instant.now().plusSeconds(3600));

        assertThatThrownBy(() -> sessionInvalidationService.invalidate(request, new MockHttpServletResponse()))
                .isInstanceOf(IllegalStateException.class);

        verify(refreshTokenService, never()).deleteSession(any(), any());
        verify(tokenBlacklistService, never()).blacklist(any(), any());
    }

    @Test
    void 유효한_토큰이면_블랙리스트_등록과_리프레시_토큰_삭제_및_쿠키_제거를_수행한다() {

        MockHttpServletRequest request = new MockHttpServletRequest();
        setIdentity(request, null, Instant.now().plusSeconds(3600));
        MockHttpServletResponse response = new MockHttpServletResponse();

        sessionInvalidationService.invalidate(request, response);

        verify(tokenBlacklistService).blacklist(org.mockito.ArgumentMatchers.eq(JTI), any(Duration.class));
        verify(refreshTokenService).delete(MEMBER_ID);
        verify(authCookieUtil).clearCookie(response, "accessToken");
        verify(authCookieUtil).clearCookie(response, "refreshToken");
    }

    @Test
    void 토큰이_없으면_블랙리스트_등록과_리프레시_토큰_삭제_없이_쿠키만_제거한다() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        sessionInvalidationService.invalidate(request, response);

        verify(tokenBlacklistService, never()).blacklist(any(), any());
        verify(refreshTokenService, never()).delete(any());
        verify(authCookieUtil).clearCookie(response, "accessToken");
        verify(authCookieUtil).clearCookie(response, "refreshToken");
    }

    @Test
    void 유효하지_않은_토큰이면_블랙리스트_등록과_리프레시_토큰_삭제_없이_쿠키만_제거한다() {

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer invalid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        sessionInvalidationService.invalidate(request, response);

        verify(tokenBlacklistService, never()).blacklist(any(), any());
        verify(refreshTokenService, never()).delete(any());
        verify(authCookieUtil).clearCookie(response, "accessToken");
        verify(authCookieUtil).clearCookie(response, "refreshToken");
    }

    @Test
    void 인증_직후_만료되어도_FCM_세션을_폐기한다() {
        UUID sessionId = UUID.randomUUID();
        var request = new MockHttpServletRequest();
        setIdentity(request, sessionId, Instant.now().minusSeconds(1));

        sessionInvalidationService.invalidate(request, new MockHttpServletResponse());

        verify(fcmSessions).revoke(MEMBER_ID, sessionId);
        verify(refreshTokenService).deleteSession(MEMBER_ID, sessionId);
        verify(tokenBlacklistService, never()).blacklist(any(), any());
    }

    private void setIdentity(MockHttpServletRequest request, UUID sessionId, Instant expiresAt) {
        request.setAttribute(SessionInvalidationService.LOGOUT_IDENTITY,
                new JwtUtil.LogoutIdentity(MEMBER_ID, sessionId, JTI, expiresAt));
    }
}
