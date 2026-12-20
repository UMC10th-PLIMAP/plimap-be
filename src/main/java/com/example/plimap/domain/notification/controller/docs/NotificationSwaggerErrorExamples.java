package com.example.plimap.domain.notification.controller.docs;

import static com.example.plimap.global.swagger.CommonSwaggerErrorExamples.JSON_MESSAGE_SEPARATOR;
import static com.example.plimap.global.swagger.CommonSwaggerErrorExamples.JSON_PREFIX;
import static com.example.plimap.global.swagger.CommonSwaggerErrorExamples.JSON_SUFFIX;

final class NotificationSwaggerErrorExamples {

    static final String PAGE_SIZE_VALIDATION_FAILED =
            JSON_PREFIX + "COMMON_400_VALIDATION_FAILED"
                    + JSON_MESSAGE_SEPARATOR + "페이지 크기는 1 이상이어야 합니다." + JSON_SUFFIX;
    static final String INVALID_CURSOR =
            JSON_PREFIX + "COMMON_400_INVALID_CURSOR"
                    + JSON_MESSAGE_SEPARATOR + "잘못된 커서 값입니다." + JSON_SUFFIX;

    static final String NOTIFICATION_ID_VALIDATION_FAILED =
            JSON_PREFIX + "COMMON_400_VALIDATION_FAILED"
                    + JSON_MESSAGE_SEPARATOR + "알림 ID는 1 이상이어야 합니다." + JSON_SUFFIX;
    static final String MEMBER_SUSPENDED =
            JSON_PREFIX + "MEMBER_SUSPENDED"
                    + JSON_MESSAGE_SEPARATOR + "관리자에 의해 2026-12-16 09:00까지 정지된 계정입니다." + JSON_SUFFIX;
    static final String MEMBER_WITHDRAWN =
            JSON_PREFIX + "MEMBER_WITHDRAWN"
                    + JSON_MESSAGE_SEPARATOR + "탈퇴한 계정입니다." + JSON_SUFFIX;
    static final String SETTINGS_EMPTY = JSON_PREFIX + "COMMON_400_VALIDATION_FAILED"
            + JSON_MESSAGE_SEPARATOR + "변경할 알림 설정을 하나 이상 입력해 주세요." + JSON_SUFFIX;
    static final String SETTINGS_NULL = JSON_PREFIX + "COMMON_400_VALIDATION_FAILED"
            + JSON_MESSAGE_SEPARATOR + "알림 설정은 null일 수 없습니다." + JSON_SUFFIX;

    private NotificationSwaggerErrorExamples() {
    }
}
