package com.example.plimap.domain.notification.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

/** 일일 한도와 PIN별 발송 간격을 판정한다. */
@Component
public class NotificationPushAdmissionPolicy {
    private static final int DAILY_LIMIT = 10;
    private static final Duration PIN_INTERVAL = Duration.ofHours(1);
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    // 회원별 KST 날짜를 집계 기준으로 사용한다.
    public LocalDate quotaDate(Instant now) {
        return now.atZone(KST).toLocalDate();
    }

    public Decision evaluate(boolean admittedToday, boolean admittedBefore, long dailyCount,
                             String type, Instant pinNextAllowedAt, Instant now) {
        if (isMandatory(type) || !requiresDailyAdmission(admittedToday, admittedBefore)) {
            return Decision.ALLOWED;
        }
        if (dailyCount >= DAILY_LIMIT) {
            return Decision.DAILY_LIMIT;
        }
        // PIN 슬롯은 논리 발송을 처음 허용할 때 기록한다.
        if (!admittedBefore && "PIN_LIKED".equals(type)
                && pinNextAllowedAt != null && now.isBefore(pinNextAllowedAt)) {
            return Decision.PIN_HOURLY_LIMIT;
        }
        return Decision.ALLOWED;
    }

    // 날짜를 넘긴 재시도는 새 날짜의 할당을 사용한다.
    public boolean requiresDailyAdmission(boolean admittedToday, boolean admittedBefore) {
        return !admittedToday;
    }

    public boolean isMandatory(String type) {
        return "SUSPENSION".equals(type);
    }

    public Instant nextPinAllowedAt(Instant now) {
        return now.plus(PIN_INTERVAL);
    }

    // 기술적 보존 기준이며 인앱 알림의 물리 삭제와 연결하지 않는다.
    public LocalDate historyCutoff(Instant now) {
        return quotaDate(now).minusDays(30);
    }

    public enum Decision {
        ALLOWED, DAILY_LIMIT, PIN_HOURLY_LIMIT
    }
}
