package com.example.plimap.domain.pin.util;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class PinRegistrationDayTest {

    @ParameterizedTest
    @CsvSource({
            "2026-12-01T14:59:59Z, 2026-12-01",
            "2026-12-01T15:00:00Z, 2026-12-02"
    })
    void 등록일은_KST_자정에_바뀐다(Instant now, LocalDate expected) {
        // given
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        // when
        LocalDate today = PinRegistrationDay.today(clock);

        // then
        assertThat(today).isEqualTo(expected);
    }
}
