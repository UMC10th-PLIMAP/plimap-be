package com.example.plimap.domain.todaysong.controller.docs;

import static com.example.plimap.global.swagger.CommonSwaggerErrorExamples.JSON_MESSAGE_SEPARATOR;
import static com.example.plimap.global.swagger.CommonSwaggerErrorExamples.JSON_PREFIX;
import static com.example.plimap.global.swagger.CommonSwaggerErrorExamples.JSON_SUFFIX;

final class TodaySongSwaggerErrorExamples {

    static final String TODAY_SONG_INVALID_REACTION_EMOJI =
            JSON_PREFIX + "TODAY_SONG_INVALID_REACTION_EMOJI"
                    + JSON_MESSAGE_SEPARATOR + "유효한 반응 이모지를 선택해 주세요." + JSON_SUFFIX;

    static final String TODAY_SONG_INVALID_CURSOR =
            JSON_PREFIX + "TODAY_SONG_INVALID_CURSOR"
                    + JSON_MESSAGE_SEPARATOR + "반응 목록 커서가 올바르지 않습니다." + JSON_SUFFIX;

    static final String TODAY_SONG_SELF_REACTION_FORBIDDEN =
            JSON_PREFIX + "TODAY_SONG_SELF_REACTION_FORBIDDEN"
                    + JSON_MESSAGE_SEPARATOR + "내 오늘의 곡에는 반응할 수 없습니다." + JSON_SUFFIX;

    static final String TODAY_SONG_REACTIONS_FORBIDDEN =
            JSON_PREFIX + "TODAY_SONG_REACTIONS_FORBIDDEN"
                    + JSON_MESSAGE_SEPARATOR + "작성자만 반응 목록을 조회할 수 있습니다." + JSON_SUFFIX;

    static final String TODAY_SONG_EXPIRED =
            JSON_PREFIX + "TODAY_SONG_EXPIRED"
                    + JSON_MESSAGE_SEPARATOR + "기간이 지난 오늘의 곡이에요." + JSON_SUFFIX;

    static final String CREATE_VALIDATION_FAILED =
            JSON_PREFIX + "COMMON_400_VALIDATION_FAILED"
                    + JSON_MESSAGE_SEPARATOR + "재생 시작 위치는 0밀리초 이상이어야 합니다." + JSON_SUFFIX;

    static final String ID_VALIDATION_FAILED =
            JSON_PREFIX + "COMMON_400_VALIDATION_FAILED"
                    + JSON_MESSAGE_SEPARATOR + "오늘의 곡 ID는 양수여야 합니다." + JSON_SUFFIX;

    static final String TODAY_SONG_INVALID_CLIP =
            JSON_PREFIX + "TODAY_SONG_INVALID_CLIP"
                    + JSON_MESSAGE_SEPARATOR + "재생 구간을 다시 골라 주세요." + JSON_SUFFIX;

    static final String TODAY_SONG_INVALID_MOOD =
            JSON_PREFIX + "TODAY_SONG_INVALID_MOOD"
                    + JSON_MESSAGE_SEPARATOR + "유효한 기분 이모지를 선택해 주세요." + JSON_SUFFIX;

    static final String TODAY_SONG_FORBIDDEN =
            JSON_PREFIX + "TODAY_SONG_FORBIDDEN"
                    + JSON_MESSAGE_SEPARATOR + "오늘의 곡을 변경할 권한이 없습니다." + JSON_SUFFIX;

    static final String TODAY_SONG_NOT_FOUND =
            JSON_PREFIX + "TODAY_SONG_NOT_FOUND"
                    + JSON_MESSAGE_SEPARATOR + "오늘의 곡을 찾을 수 없습니다." + JSON_SUFFIX;

    static final String TODAY_SONG_REGISTRATION_CONFLICT =
            JSON_PREFIX + "TODAY_SONG_REGISTRATION_CONFLICT"
                    + JSON_MESSAGE_SEPARATOR + "지금은 오늘의 곡을 등록할 수 없습니다." + JSON_SUFFIX;

    static final String TRACK_SELECTED_TRACK_CACHE_NOT_FOUND =
            JSON_PREFIX + "TRACK_SELECTED_TRACK_CACHE_NOT_FOUND"
                    + JSON_MESSAGE_SEPARATOR + "선택한 곡 정보가 만료되었거나 존재하지 않습니다." + JSON_SUFFIX;

    static final String TRACK_YOUTUBE_VIDEO_ID_NOT_FOUND =
            JSON_PREFIX + "TRACK_YOUTUBE_VIDEO_ID_NOT_FOUND"
                    + JSON_MESSAGE_SEPARATOR + "선택한 곡의 YouTube videoId가 존재하지 않습니다." + JSON_SUFFIX;

    static final String TRACK_CACHE_ERROR =
            JSON_PREFIX + "TRACK_CACHE_ERROR"
                    + JSON_MESSAGE_SEPARATOR + "곡 캐시 처리 중 오류가 발생했습니다." + JSON_SUFFIX;

    static final String TRACK_SELECTED_TRACK_CACHE_READER_NOT_AVAILABLE =
            JSON_PREFIX + "TRACK_SELECTED_TRACK_CACHE_READER_NOT_AVAILABLE"
                    + JSON_MESSAGE_SEPARATOR + "선택 곡 캐시 조회 기능을 사용할 수 없습니다." + JSON_SUFFIX;

    static final String TRACK_SELECTED_TRACK_CACHE_INVALID =
            JSON_PREFIX + "TRACK_SELECTED_TRACK_CACHE_INVALID"
                    + JSON_MESSAGE_SEPARATOR + "선택 곡 캐시 데이터가 올바르지 않습니다." + JSON_SUFFIX;

    static final String MEMBER_NOT_FOUND =
            JSON_PREFIX + "MEMBER_NOT_FOUND"
                    + JSON_MESSAGE_SEPARATOR + "존재하지 않는 사용자입니다." + JSON_SUFFIX;

    static final String MEMBER_SUSPENDED =
            JSON_PREFIX + "MEMBER_SUSPENDED"
                    + JSON_MESSAGE_SEPARATOR + "관리자에 의해 2026-12-01 18:00까지 정지된 계정입니다." + JSON_SUFFIX;

    static final String MEMBER_WITHDRAWN =
            JSON_PREFIX + "MEMBER_WITHDRAWN"
                    + JSON_MESSAGE_SEPARATOR + "탈퇴한 계정입니다." + JSON_SUFFIX;

    private TodaySongSwaggerErrorExamples() {
    }
}
