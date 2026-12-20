package com.example.plimap.domain.home.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class WeeklyTrackRankingPeriodTest {

    @Test
    void KST_실행일의_전날과_최근7일의_UTC_경계를_계산한다() {
        // given
        Instant execution = Instant.parse("2026-11-28T15:00:00Z");

        // when
        var baseDate = WeeklyTrackRankingPeriod.baseDateAt(execution);
        var period = WeeklyTrackRankingPeriod.from(baseDate);

        // then
        assertThat(baseDate).isEqualTo(LocalDate.of(2026, 11, 28));
        assertThat(period.startInclusive()).isEqualTo(Instant.parse("2026-11-21T15:00:00Z"));
        assertThat(period.endExclusive()).isEqualTo(execution);
        assertThat(WeeklyTrackRankingPeriod.baseDateAt(execution.minusNanos(1)))
                .isEqualTo(baseDate.minusDays(1));
    }

    @Test
    void 연도와_월이_바뀌어도_7일을_계산한다() {
        // given & when
        var period = WeeklyTrackRankingPeriod.from(LocalDate.of(2027, 1, 1));

        // then
        assertThat(period.startInclusive()).isEqualTo(Instant.parse("2026-12-25T15:00:00Z"));
        assertThat(period.endExclusive()).isEqualTo(Instant.parse("2027-01-01T15:00:00Z"));
    }
}
