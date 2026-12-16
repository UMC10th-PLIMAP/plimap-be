package com.example.plimap.domain.notification.exception;

import com.example.plimap.global.apiPayload.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum NotificationSuccessCode implements BaseSuccessCode {

    NOTIFICATIONS_RETRIEVED(
            HttpStatus.OK,
            "NOTIFICATION_NOTIFICATIONS_RETRIEVED_SUCCESS",
            "알림 목록을 조회했습니다."
    ),
    SETTINGS_RETRIEVED(HttpStatus.OK, "NOTIFICATION_SETTINGS_RETRIEVED_SUCCESS", "알림 설정을 조회했습니다."),
    SETTINGS_UPDATED(HttpStatus.OK, "NOTIFICATION_SETTINGS_UPDATED_SUCCESS", "알림 설정을 변경했습니다."),
    READ(HttpStatus.OK, "NOTIFICATION_READ_SUCCESS", "알림을 읽음 처리했습니다."),
    ALL_READ(HttpStatus.OK, "NOTIFICATION_ALL_READ_SUCCESS", "모든 알림을 읽음 처리했습니다."),
    UNREAD_COUNT_RETRIEVED(HttpStatus.OK, "NOTIFICATION_UNREAD_COUNT_RETRIEVED_SUCCESS", "미읽음 알림 수를 조회했습니다."),
    DEVICE_TOKEN_REGISTERED(HttpStatus.OK, "NOTIFICATION_DEVICE_TOKEN_REGISTERED_SUCCESS", "FCM 토큰을 등록했습니다."),
    DEVICE_TOKEN_DELETED(HttpStatus.OK, "NOTIFICATION_DEVICE_TOKEN_DELETED_SUCCESS", "FCM 토큰을 삭제했습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
