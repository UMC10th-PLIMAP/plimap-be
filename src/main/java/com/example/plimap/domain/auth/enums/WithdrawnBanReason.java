package com.example.plimap.domain.auth.enums;

// 재가입 제한 사유. 제한 기간(14일)은 같고 운영 통계용으로만 구분한다.
public enum WithdrawnBanReason {
    VOLUNTARY,
    PENALTY
}
