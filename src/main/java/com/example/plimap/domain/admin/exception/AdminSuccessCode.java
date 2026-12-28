package com.example.plimap.domain.admin.exception;

import com.example.plimap.global.apiPayload.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AdminSuccessCode implements BaseSuccessCode {

    ME_FETCHED(HttpStatus.OK, "ADMIN_ME_FETCHED_SUCCESS", "관리자 계정 정보를 조회했습니다."),
    PIN_PENALTY_REVIEWED(HttpStatus.OK, "ADMIN_PIN_PENALTY_REVIEWED_SUCCESS", "PIN 신고 검토가 반영되었습니다."),
    PROFILE_PENALTY_REVIEWED(HttpStatus.OK, "ADMIN_PROFILE_PENALTY_REVIEWED_SUCCESS", "프로필 신고 검토가 반영되었습니다."),
    PIN_SANCTION_GRANTED(HttpStatus.OK, "ADMIN_PIN_SANCTION_GRANTED_SUCCESS", "PIN 신고에 대한 최종 제재가 반영되었습니다."),
    MEMBER_SANCTION_GRANTED(HttpStatus.OK, "ADMIN_MEMBER_SANCTION_GRANTED_SUCCESS", "프로필 신고에 대한 최종 제재가 반영되었습니다."),
    PIN_REPORT_PROCESSED(HttpStatus.OK, "ADMIN_PIN_REPORT_PROCESSED_SUCCESS", "핀 신고를 처리했습니다."),
    PROFILE_REPORT_PROCESSED(HttpStatus.OK, "ADMIN_PROFILE_REPORT_PROCESSED_SUCCESS", "프로필 신고를 처리했습니다."),
    REPORTED_PINS_FETCHED(HttpStatus.OK, "ADMIN_REPORTED_PINS_FETCHED_SUCCESS", "신고 누적 게시물 목록을 조회했습니다."),
    REPORTED_MEMBERS_FETCHED(HttpStatus.OK, "ADMIN_REPORTED_MEMBERS_FETCHED_SUCCESS", "신고된 프로필 목록을 조회했습니다."),
    MEMBERS_FETCHED(HttpStatus.OK, "ADMIN_MEMBERS_FETCHED_SUCCESS", "회원 목록을 조회했습니다."),
    MEMBER_DETAIL_FETCHED(HttpStatus.OK, "ADMIN_MEMBER_DETAIL_FETCHED_SUCCESS", "회원 상세 정보를 조회했습니다."),
    MEMBER_NICKNAME_REGENERATED(HttpStatus.OK, "ADMIN_MEMBER_NICKNAME_REGENERATED_SUCCESS", "회원 닉네임을 재생성했습니다."),
    MEMBER_INTERNAL_CHANGED(HttpStatus.OK, "ADMIN_MEMBER_INTERNAL_CHANGED_SUCCESS", "내부 계정 여부를 변경했습니다."),
    MEMBER_EMAIL_FETCHED(HttpStatus.OK, "ADMIN_MEMBER_EMAIL_FETCHED_SUCCESS", "회원 이메일 원문을 조회했습니다."),
    ACTION_LOGS_FETCHED(HttpStatus.OK, "ADMIN_ACTION_LOGS_FETCHED_SUCCESS", "관리자 활동 로그를 조회했습니다."),
    DASHBOARD_FETCHED(HttpStatus.OK, "ADMIN_DASHBOARD_FETCHED_SUCCESS", "관리자 대시보드를 조회했습니다."),
    WEEKLY_RANKING_FETCHED(HttpStatus.OK, "ADMIN_WEEKLY_RANKING_FETCHED_SUCCESS", "주간 랭킹 현황을 조회했습니다."),
    RANKING_TRACK_EXCLUDED(HttpStatus.OK, "ADMIN_RANKING_TRACK_EXCLUDED_SUCCESS", "곡을 주간 랭킹에서 제외했습니다."),
    GENRE_MAPPINGS_FETCHED(HttpStatus.OK, "ADMIN_GENRE_MAPPINGS_FETCHED_SUCCESS", "장르 매핑을 조회했습니다."),
    GENRE_MAPPING_SAVED(HttpStatus.OK, "ADMIN_GENRE_MAPPING_SAVED_SUCCESS", "장르 매핑을 저장했습니다."),
    TRACK_DETAIL_FETCHED(HttpStatus.OK, "ADMIN_TRACK_DETAIL_FETCHED_SUCCESS", "곡 상세를 조회했습니다."),
    TRACK_GENRE_OVERRIDDEN(HttpStatus.OK, "ADMIN_TRACK_GENRE_OVERRIDDEN_SUCCESS", "곡 장르를 지정했습니다."),
    TRACK_VIDEO_CHANGED(HttpStatus.OK, "ADMIN_TRACK_VIDEO_CHANGED_SUCCESS", "곡의 YouTube 영상을 교체했습니다."),
    TRACK_PLAYBACK_FAILURE_CLEARED(HttpStatus.OK, "ADMIN_TRACK_PLAYBACK_FAILURE_CLEARED_SUCCESS",
            "곡의 재생 실패 기록을 초기화했습니다."),
    MAGAZINE_FETCHED(HttpStatus.OK, "ADMIN_MAGAZINE_FETCHED_SUCCESS", "매거진 게시물을 조회했습니다."),
    MAGAZINE_DETAIL_FETCHED(HttpStatus.OK, "ADMIN_MAGAZINE_DETAIL_FETCHED_SUCCESS", "매거진 게시물 상세를 조회했습니다."),
    MAGAZINE_VISIBILITY_CHANGED(HttpStatus.OK, "ADMIN_MAGAZINE_VISIBILITY_CHANGED_SUCCESS", "매거진 노출 여부를 변경했습니다."),
    MAGAZINE_SYNCED(HttpStatus.OK, "ADMIN_MAGAZINE_SYNCED_SUCCESS", "매거진 동기화를 실행했습니다. 결과는 sync.status를 확인해 주세요."),
    RANKING_TRACK_INCLUDED(HttpStatus.OK, "ADMIN_RANKING_TRACK_INCLUDED_SUCCESS", "곡의 주간 랭킹 제외를 해제했습니다."),
    INQUIRIES_FETCHED(HttpStatus.OK, "ADMIN_INQUIRIES_FETCHED_SUCCESS", "문의 목록을 조회했습니다."),
    INQUIRY_DETAIL_FETCHED(HttpStatus.OK, "ADMIN_INQUIRY_DETAIL_FETCHED_SUCCESS", "문의 상세 정보를 조회했습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
