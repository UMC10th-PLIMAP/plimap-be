package com.example.plimap.domain.home.exception;

import com.example.plimap.global.apiPayload.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum HomeSuccessCode implements BaseSuccessCode {

    WEEKLY_TOP_TRACKS(
            HttpStatus.OK,
            "HOME_WEEKLY_TOP_TRACKS_SUCCESS",
            "주간 인기 곡 조회에 성공했습니다."),

    MAGAZINE_FETCHED(
            HttpStatus.OK,
            "HOME_MAGAZINE_FETCHED_SUCCESS",
            "홈 매거진을 조회했습니다."),

    MAGAZINE_DETAIL_FETCHED(
            HttpStatus.OK,
            "HOME_MAGAZINE_DETAIL_FETCHED_SUCCESS",
            "매거진 게시물 상세를 조회했습니다."),

    CONTEXT_FETCHED(
            HttpStatus.OK,
            "HOME_CONTEXT_FETCHED_SUCCESS",
            "홈 컨텍스트를 조회했습니다."
    );

    private final HttpStatus status;
    private final String code;
    private final String message;
}
