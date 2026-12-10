package com.example.plimap.domain.notification.controller;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.notification.controller.docs.FcmDeviceTokenControllerDocs;
import com.example.plimap.domain.notification.dto.request.DeviceTokenRequest;
import com.example.plimap.domain.notification.exception.FcmSessionErrorCode;
import com.example.plimap.domain.notification.exception.NotificationException;
import com.example.plimap.domain.notification.exception.NotificationSuccessCode;
import com.example.plimap.domain.notification.service.command.FcmSessionCommandService;
import com.example.plimap.global.apiPayload.ApiResponse;
import com.example.plimap.global.security.JwtUtil;
import com.example.plimap.global.security.TokenResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v2/notifications/device-token")
public class FcmDeviceTokenController implements FcmDeviceTokenControllerDocs {

    private final FcmSessionCommandService sessions;
    private final JwtUtil jwtUtil;

    @Override
    @PutMapping
    public ApiResponse<Void> register(@AuthenticationPrincipal AuthMember member, HttpServletRequest request,
                                      @Valid @RequestBody DeviceTokenRequest.SessionRegistration registration) {
        sessions.register(member.getMember().getId(), sessionId(request), registration.token());
        return ApiResponse.success(NotificationSuccessCode.DEVICE_TOKEN_REGISTERED, null);
    }

    @Override
    @DeleteMapping
    public ApiResponse<Void> delete(@AuthenticationPrincipal AuthMember member, HttpServletRequest request) {
        sessions.delete(member.getMember().getId(), sessionId(request));
        return ApiResponse.success(NotificationSuccessCode.DEVICE_TOKEN_DELETED, null);
    }

    private UUID sessionId(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new NotificationException(FcmSessionErrorCode.RELOGIN_REQUIRED);
        }
        UUID sessionId = jwtUtil.getFcmSessionId(TokenResolver.resolve(request));
        if (sessionId == null) {
            throw new NotificationException(FcmSessionErrorCode.RELOGIN_REQUIRED);
        }
        return sessionId;
    }
}
