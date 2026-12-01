package com.example.plimap.domain.auth.service.command;

import com.example.plimap.domain.auth.enums.WithdrawnBanReason;

public interface WithdrawnBanCommandService {

    // 회원의 소셜 계정마다 14일 재가입 제한 기록을 남긴다. SocialAccount를 지우기 전에 호출해야 한다.
    void banMember(Long memberId, WithdrawnBanReason reason);

    int deleteExpired();
}
