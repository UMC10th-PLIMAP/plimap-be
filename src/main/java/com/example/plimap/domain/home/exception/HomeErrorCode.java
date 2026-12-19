package com.example.plimap.domain.home.exception;

import com.example.plimap.global.apiPayload.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum HomeErrorCode implements BaseErrorCode {
    WEEKLY_RANKING_ALREADY_RUNNING(HttpStatus.CONFLICT, "HOME_WEEKLY_RANKING_ALREADY_RUNNING",
            "해당 기준일의 주간 랭킹 집계가 이미 실행 중입니다."),
    RANKING_TRACK_NOT_FOUND(HttpStatus.NOT_FOUND, "HOME_RANKING_TRACK_NOT_FOUND", "존재하지 않는 곡입니다."),
    MAGAZINE_POST_NOT_FOUND(HttpStatus.NOT_FOUND, "HOME_MAGAZINE_POST_NOT_FOUND", "존재하지 않는 매거진 게시물입니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
