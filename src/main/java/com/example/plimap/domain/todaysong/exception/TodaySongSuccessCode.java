package com.example.plimap.domain.todaysong.exception;

import com.example.plimap.global.apiPayload.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TodaySongSuccessCode implements BaseSuccessCode {
    TODAY_SONG_VIEW_SUCCESS(HttpStatus.OK, "TODAY_SONG_VIEW_SUCCESS", "오늘의 곡 읽음 요청을 처리했습니다."),
    TODAY_SONG_REACTED_SUCCESS(HttpStatus.OK, "TODAY_SONG_REACTED_SUCCESS", "오늘의 곡 반응을 저장했습니다."),
    TODAY_SONG_REACTIONS_RETRIEVED_SUCCESS(HttpStatus.OK, "TODAY_SONG_REACTIONS_RETRIEVED_SUCCESS", "반응한 사람을 조회했습니다."),
    TODAY_SONG_EMOJIS_RETRIEVED(HttpStatus.OK, "TODAY_SONG_EMOJIS_RETRIEVED", "오늘의 곡 기분 이모지를 조회했습니다."),

    TODAY_SONG_CREATED(HttpStatus.CREATED, "TODAY_SONG_CREATED", "오늘의 곡이 등록되었습니다."),
    TODAY_SONG_SLOTS_RETRIEVED(HttpStatus.OK, "TODAY_SONG_SLOTS_RETRIEVED", "오늘의 곡 홈 슬롯을 조회했습니다."),
    TODAY_SONG_RETRIEVED(HttpStatus.OK, "TODAY_SONG_RETRIEVED", "오늘의 곡을 조회했습니다."),
    TODAY_SONG_ARCHIVED(HttpStatus.OK, "TODAY_SONG_ARCHIVED", "오늘의 곡이 보관되었습니다."),
    TODAY_SONG_DELETED(HttpStatus.OK, "TODAY_SONG_DELETED", "오늘의 곡이 삭제되었습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
