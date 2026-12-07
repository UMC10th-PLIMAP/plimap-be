package com.example.plimap.domain.admin.exception;

import com.example.plimap.global.apiPayload.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AdminErrorCode implements BaseErrorCode {

    PENALTY_GRANT_NOT_SUPPORTED(
            HttpStatus.BAD_REQUEST,
            "ADMIN_PENALTY_GRANT_NOT_SUPPORTED",
            "벌점 부여는 이 API에서 더 이상 지원하지 않습니다. 최종 제재 API를 이용해 주세요."
    ),
    INVALID_ACTION_LOG_PERIOD(
            HttpStatus.BAD_REQUEST,
            "ADMIN_INVALID_ACTION_LOG_PERIOD",
            "조회 기간은 최대 1년이며, 시작일은 종료일보다 늦을 수 없습니다."
    ),
    INVALID_GENRE(
            HttpStatus.BAD_REQUEST,
            "ADMIN_INVALID_GENRE",
            "선택할 수 없는 장르입니다."
    );

    private final HttpStatus status;
    private final String code;
    private final String message;
}
