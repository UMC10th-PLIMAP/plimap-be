package com.example.plimap.domain.notification.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

/** 확정된 상한과 기획 확인 중인 집계 기준을 Worker 및 SQL과 분리한다. */
@Component
public class NotificationPushAdmissionPolicy {
    private static final int DAILY_LIMIT = 10;
    private static final Duration PIN_INTERVAL = Duration.ofHours(1);
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    // 잠정 기준: 회원별 KST 날짜. 날짜를 넘긴 재시도에는 새 날짜의 할당을 사용한다.
    public LocalDate quotaDate(Instant now) {
        return now.atZone(KST).toLocalDate();
    }

    public Decision evaluate(boolean admittedToday, boolean admittedBefore, long dailyCount,
                             String type, Instant pinNextAllowedAt, Instant now) {
        if (!requiresDailyAdmission(admittedToday, admittedBefore)) {
            return Decision.ALLOWED;
        }
        // 필수 푸시도 일일 제한 대상이다. 실제 필수 알림 발송 경로는 아직 지원하지 않는다.
        if (dailyCount >= DAILY_LIMIT) {
            return Decision.DAILY_LIMIT;
        }
        // 잠정 기준: 최초 논리 발송 허용 시각 기준. 기기별 시도/재시도로 슬롯을 연장하지 않는다.
        if (!admittedBefore && "PIN_LIKED".equals(type)
                && pinNextAllowedAt != null && now.isBefore(pinNextAllowedAt)) {
            return Decision.PIN_HOURLY_LIMIT;
        }
        return Decision.ALLOWED;
    }

    // 잠정 기준을 바꾸더라도 Worker/전송 경로를 변경하지 않도록 날짜 초과 재시도 정책을 분리한다.
    public boolean requiresDailyAdmission(boolean admittedToday, boolean admittedBefore) {
        return !admittedToday;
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
