package com.example.plimap.domain.auth.service.command;

import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import java.time.Instant;

public interface WithdrawnBanCommandService {

    // 회원의 소셜 계정마다 14일 재가입 제한 기록을 남긴다. SocialAccount를 지우기 전에 호출해야 한다.
    void banMember(Long memberId, WithdrawnBanReason reason);

    // 탈퇴 시각을 지정한다. 이전 정책 탈퇴자를 옮길 때 만료일을 원래 탈퇴일 + 14일로 맞춘다(정책 2-7).
    void banMember(Long memberId, WithdrawnBanReason reason, Instant withdrawnAt);

    int deleteExpired();
}
