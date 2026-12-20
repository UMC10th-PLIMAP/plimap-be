package com.example.plimap.domain.notification.exception;

import com.example.plimap.global.apiPayload.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum FcmSessionErrorCode implements BaseErrorCode {
    RELOGIN_REQUIRED(HttpStatus.UNAUTHORIZED, "FCM_RELOGIN_REQUIRED", "푸시 알림 등록을 위해 다시 로그인해 주세요."),
    SESSION_INACTIVE(HttpStatus.UNAUTHORIZED, "FCM_SESSION_INACTIVE", "푸시 알림 세션이 만료되었거나 종료되었습니다."),
    TOKEN_CONFLICT(HttpStatus.CONFLICT, "FCM_TOKEN_CONFLICT", "다른 세션에 등록된 토큰입니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
