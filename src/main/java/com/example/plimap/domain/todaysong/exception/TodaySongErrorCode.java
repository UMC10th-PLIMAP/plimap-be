package com.example.plimap.domain.todaysong.exception;

import com.example.plimap.global.apiPayload.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TodaySongErrorCode implements BaseErrorCode {
    TODAY_SONG_INVALID_REACTION_EMOJI(
            HttpStatus.BAD_REQUEST, "TODAY_SONG_INVALID_REACTION_EMOJI", "유효한 반응 이모지를 선택해 주세요."),
    TODAY_SONG_INVALID_CURSOR(
            HttpStatus.BAD_REQUEST, "TODAY_SONG_INVALID_CURSOR", "반응 목록 커서가 올바르지 않습니다."),
    TODAY_SONG_SELF_REACTION_FORBIDDEN(
            HttpStatus.FORBIDDEN, "TODAY_SONG_SELF_REACTION_FORBIDDEN", "내 오늘의 곡에는 반응할 수 없습니다."),
    TODAY_SONG_REACTIONS_FORBIDDEN(
            HttpStatus.FORBIDDEN, "TODAY_SONG_REACTIONS_FORBIDDEN", "작성자만 반응 목록을 조회할 수 있습니다."),
    TODAY_SONG_EXPIRED(
            HttpStatus.CONFLICT, "TODAY_SONG_EXPIRED", "기간이 지난 오늘의 곡이에요."),

    TODAY_SONG_NOT_FOUND(HttpStatus.NOT_FOUND, "TODAY_SONG_NOT_FOUND", "오늘의 곡을 찾을 수 없습니다."),
    TODAY_SONG_FORBIDDEN(HttpStatus.FORBIDDEN, "TODAY_SONG_FORBIDDEN", "오늘의 곡을 변경할 권한이 없습니다."),
    TODAY_SONG_REGISTRATION_CONFLICT(
            HttpStatus.CONFLICT, "TODAY_SONG_REGISTRATION_CONFLICT", "지금은 오늘의 곡을 등록할 수 없습니다."
    ),
    TODAY_SONG_INVALID_CLIP(HttpStatus.BAD_REQUEST, "TODAY_SONG_INVALID_CLIP", "재생 구간을 다시 골라 주세요."),
    TODAY_SONG_INVALID_MOOD(HttpStatus.BAD_REQUEST, "TODAY_SONG_INVALID_MOOD", "유효한 기분 이모지를 선택해 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
