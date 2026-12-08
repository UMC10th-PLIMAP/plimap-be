package com.example.plimap.domain.auth.dto;

import com.example.plimap.domain.auth.enums.AuthProvider;

// 관리자 회원 목록용 소셜 계정 요약(이메일·가입 경로).
public record SocialAccountSummary(String email, AuthProvider provider) {
}
