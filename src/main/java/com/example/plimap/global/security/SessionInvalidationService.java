package com.example.plimap.global.security;

import com.example.plimap.domain.notification.service.command.FcmSessionCommandService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SessionInvalidationService {

    static final String LOGOUT_IDENTITY = SessionInvalidationService.class.getName() + ".identity";

    private final TokenBlacklistService tokenBlacklistService;
    private final RefreshTokenService refreshTokenService;
    private final AuthCookieUtil authCookieUtil;
    private final FcmSessionCommandService fcmSessions;

    public void invalidate(HttpServletRequest request, HttpServletResponse response) {
        if (request.getAttribute(LOGOUT_IDENTITY) instanceof JwtUtil.LogoutIdentity identity) {
            Duration ttl = Duration.between(Instant.now(), identity.expiresAt());
            if (identity.sessionId() != null) {
                fcmSessions.revoke(identity.memberId(), identity.sessionId());
                refreshTokenService.deleteSession(identity.memberId(), identity.sessionId());
                blacklist(identity.jti(), ttl);
            } else {
                blacklist(identity.jti(), ttl);
                refreshTokenService.delete(identity.memberId());
            }
        }

        authCookieUtil.clearCookie(response, "accessToken");
        authCookieUtil.clearCookie(response, "refreshToken");
    }

    private void blacklist(String jti, Duration ttl) {
        if (!ttl.isNegative() && !ttl.isZero()) {
            tokenBlacklistService.blacklist(jti, ttl);
        }
    }
}
