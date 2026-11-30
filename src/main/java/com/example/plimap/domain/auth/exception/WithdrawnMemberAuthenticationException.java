package com.example.plimap.domain.auth.exception;

import java.time.Instant;
import lombok.Getter;
import org.springframework.security.core.AuthenticationException;

// 탈퇴 후 14일 재가입 제한 기간에 같은 소셜 계정으로 로그인(재가입)을 시도할 때 던진다.
@Getter
public class WithdrawnMemberAuthenticationException extends AuthenticationException {

    private final Instant rejoinAvailableAt;

    public WithdrawnMemberAuthenticationException(Instant rejoinAvailableAt) {
        super("탈퇴 후 재가입 제한 기간에는 같은 소셜 계정으로 가입할 수 없습니다.");
        this.rejoinAvailableAt = rejoinAvailableAt;
    }
}
