package com.example.plimap.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NotificationPushNightPolicyTest {
    @ParameterizedTest
    @CsvSource({
        "2026-12-17T11:59:59Z, daytime",
        "2026-12-17T12:00:00Z, 2026-12-17T23:00:00Z",
        "2026-12-17T22:59:59Z, 2026-12-17T23:00:00Z",
        "2026-12-17T23:00:00Z, daytime"
    })
    void KST_21시부터_08시_직전까지_보류한다(String now, String expected) {
        var release = NotificationPushNightPolicy.releaseAt(Instant.parse(now));
        if ("daytime".equals(expected)) {
            assertThat(release).isEmpty();
        } else {
            assertThat(release).contains(Instant.parse(expected));
        }
    }

    @Test
    void 일반_묶음은_10시_필수후보는_21시에_마감한다() {
        Instant release = Instant.parse("2026-12-17T23:00:00Z");
        assertThat(NotificationPushNightPolicy.deadline(release, false)).isEqualTo(Instant.parse("2026-12-18T01:00:00Z"));
        assertThat(NotificationPushNightPolicy.deadline(release, true)).isEqualTo(Instant.parse("2026-12-18T12:00:00Z"));
    }
}
