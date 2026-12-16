package com.example.plimap.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.notification.service.NotificationPushAdmissionPolicy.Decision;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NotificationPushAdmissionPolicyTest {
    private final NotificationPushAdmissionPolicy policy = new NotificationPushAdmissionPolicy();

    @ParameterizedTest
    @CsvSource({"2026-12-16T14:59:59.999999Z,2026-12-16", "2026-12-16T15:00:00Z,2026-12-17"})
    void KST_자정에_집계날짜가_변경된다(String now, LocalDate expected) {
        // when / then
        assertThat(policy.quotaDate(Instant.parse(now))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"9,ALLOWED", "10,DAILY_LIMIT", "11,DAILY_LIMIT"})
    void 일일_최대_10건을_허용한다(long count, Decision expected) {
        // when / then
        assertThat(policy.evaluate(false, false, count, "FOLLOW", null, Instant.now())).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"-1,PIN_HOURLY_LIMIT", "0,ALLOWED", "1,ALLOWED"})
    void PIN은_최초허용_60분_경계부터_다시_허용한다(long offset, Decision expected) {
        // given
        Instant allowed = Instant.parse("2026-12-16T03:00:00Z");
        Instant next = policy.nextPinAllowedAt(allowed);
        // when / then
        assertThat(next).isEqualTo(allowed.plusSeconds(3600));
        assertThat(policy.evaluate(false, false, 0, "PIN_LIKED", next, next.plusNanos(offset * 1000)))
                .isEqualTo(expected);
    }

    @Test
    void 같은날_할당은_한도에_도달해도_재사용한다() {
        // when / then
        assertThat(policy.evaluate(true, true, 10, "PIN_LIKED", Instant.MAX, Instant.now()))
                .isEqualTo(Decision.ALLOWED);
    }

    @Test
    void 전날_할당은_PIN슬롯을_재차감하지_않지만_새날짜_일일한도는_적용한다() {
        // when / then
        assertThat(policy.evaluate(false, true, 9, "PIN_LIKED", Instant.MAX, Instant.now())).isEqualTo(Decision.ALLOWED);
        assertThat(policy.evaluate(false, true, 10, "PIN_LIKED", null, Instant.now())).isEqualTo(Decision.DAILY_LIMIT);
    }

    @Test
    void 필수푸시도_일일_한도를_우회하지_않는다() {
        // when / then: 실제 필수 알림 생성/발송은 구현하지 않는다.
        assertThat(policy.evaluate(false, false, 10, "SUSPENSION", null, Instant.now())).isEqualTo(Decision.DAILY_LIMIT);
    }
}
