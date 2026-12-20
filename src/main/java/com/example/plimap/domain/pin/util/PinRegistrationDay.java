package com.example.plimap.domain.pin.util;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

// 핀 하루 1회 등록 제한의 "하루"는 KST 날짜다(정책 2-4). 등록 검사와 내 프로필 조회가 같은 기준을 쓴다.
public final class PinRegistrationDay {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private PinRegistrationDay() {
    }

    public static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(SEOUL));
    }
}
