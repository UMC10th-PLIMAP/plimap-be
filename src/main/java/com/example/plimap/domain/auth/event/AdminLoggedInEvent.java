package com.example.plimap.domain.auth.event;

// ADMIN 계정이 소셜 로그인에 성공했을 때 발행한다. admin 도메인이 활동 로그(ADMIN_LOGIN)로 남긴다.
public record AdminLoggedInEvent(Long memberId) {
}
