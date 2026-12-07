package com.example.plimap.domain.member.exception;

import com.example.plimap.global.apiPayload.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum MemberErrorCode implements BaseErrorCode {

    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "존재하지 않는 사용자입니다."),
    NOT_SUPPORT_SOCIAL_PROVIDER(HttpStatus.BAD_REQUEST, "MEMBER_NOT_SUPPORT_SOCIAL_PROVIDER", "지원하지 않는 소셜 로그인 제공자입니다."),
    INVALID_SOCIAL_PROFILE(HttpStatus.BAD_REQUEST, "MEMBER_INVALID_SOCIAL_PROFILE", "소셜 로그인 제공자로부터 올바른 사용자 정보를 받지 못했습니다."),
    NICKNAME_DUPLICATE(HttpStatus.CONFLICT, "MEMBER_NICKNAME_DUPLICATE", "이미 사용 중인 닉네임입니다."),
    NICKNAME_FORBIDDEN_WORD(HttpStatus.BAD_REQUEST, "MEMBER_NICKNAME_FORBIDDEN_WORD", "사용할 수 없는 닉네임입니다."),
    ALREADY_ONBOARDED(HttpStatus.CONFLICT, "MEMBER_ALREADY_ONBOARDED", "이미 온보딩을 완료한 사용자입니다."),
    CANNOT_FOLLOW_SELF(HttpStatus.BAD_REQUEST, "MEMBER_CANNOT_FOLLOW_SELF", "자기 자신을 팔로우할 수 없습니다."),
    ALREADY_FOLLOWING(HttpStatus.CONFLICT, "MEMBER_ALREADY_FOLLOWING", "이미 팔로우 중인 사용자입니다."),
    NOT_FOLLOWING(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOLLOWING", "팔로우 중이 아닌 사용자입니다."),
    CANNOT_UNFOLLOW_SELF(HttpStatus.BAD_REQUEST, "MEMBER_CANNOT_UNFOLLOW_SELF", "자기 자신을 언팔로우할 수 없습니다."),
    CANNOT_BLOCK_SELF(HttpStatus.BAD_REQUEST, "MEMBER_CANNOT_BLOCK_SELF", "자기 자신을 차단할 수 없습니다."),
    ALREADY_BLOCKED(HttpStatus.CONFLICT, "MEMBER_ALREADY_BLOCKED", "이미 차단한 사용자입니다."),
    NOT_BLOCKED(HttpStatus.NOT_FOUND, "MEMBER_NOT_BLOCKED", "차단하지 않은 사용자입니다."),
    PROFILE_NOT_VISIBLE(HttpStatus.NOT_FOUND, "MEMBER_PROFILE_NOT_VISIBLE", "이 프로필은 볼 수 없어요."),
    CANNOT_VIEW_SELF_PROFILE(HttpStatus.BAD_REQUEST, "MEMBER_CANNOT_VIEW_SELF_PROFILE", "본인 프로필은 내 프로필 조회 API를 이용해 주세요."),
    INVALID_PROFILE_IMAGE(HttpStatus.BAD_REQUEST, "MEMBER_INVALID_PROFILE_IMAGE", "유효하지 않은 프로필 이미지입니다."),
    PROFILE_IMAGE_UPLOAD_FAILED(HttpStatus.BAD_GATEWAY, "MEMBER_PROFILE_IMAGE_UPLOAD_FAILED", "프로필 이미지 업로드에 실패했습니다."),
    PROFILE_IMAGE_CONFLICT(HttpStatus.CONFLICT, "MEMBER_PROFILE_IMAGE_CONFLICT", "프로필이 변경되어 이미지를 저장하지 못했습니다. 다시 시도해 주세요."),
    PROFILE_IMAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "MEMBER_PROFILE_IMAGE_NOT_FOUND", "이미 프로필 이미지가 없습니다."),
    SUSPENDED(HttpStatus.FORBIDDEN, "MEMBER_SUSPENDED", "관리자에 의해 정지된 계정입니다."),
    WITHDRAWN(HttpStatus.FORBIDDEN, "MEMBER_WITHDRAWN", "탈퇴한 계정입니다."),
    PENALTY_NICKNAME_POOL_EXHAUSTED(HttpStatus.INTERNAL_SERVER_ERROR, "MEMBER_PENALTY_NICKNAME_POOL_EXHAUSTED", "벌점 부여용 닉네임 후보를 찾지 못했습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
