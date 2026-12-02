package com.example.plimap.global.batch;

import static org.assertj.core.api.Assertions.*;
import com.example.plimap.domain.home.dto.WeeklyRankingPolicy;
import java.time.*;
import org.junit.jupiter.api.Test;

class WeeklyRankingOptionsTest {
    private Clock clock(String instant) { return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC); }

    @Test
    void 한국_자정을_넘으면_자동_기준일도_바뀐다() {
        // given & when & then: retries do not pin the date across processes.
        assertThat(WeeklyRankingOptions.parse(new String[0], clock("2026-11-30T14:59:59Z")).baseDate())
                .isEqualTo(LocalDate.of(2026, 11, 29));
        assertThat(WeeklyRankingOptions.parse(new String[0], clock("2026-11-30T15:00:00Z")).baseDate())
                .isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    void 명시한_날짜는_재시도_시각과_무관하고_재집계를_지원한다() {
        // given
        String[] args = {"--ranking.base-date=2026-11-20", "--ranking.rebuild=true"};
        // when
        var result = WeeklyRankingOptions.parse(args, clock("2026-12-01T15:00:00Z"));
        // then
        assertThat(result.baseDate()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(result.policy()).isEqualTo(WeeklyRankingPolicy.REBUILD);
    }

    @Test
    void 배치에_API_AOT를_사용하면_시작을_거부한다() {
        // given
        String previous = System.getProperty("spring.aot.enabled");
        try {
            System.setProperty("spring.aot.enabled", "true");
            // when & then
            assertThat(WeeklyRankingBatchBootstrap.run(new String[0])).isEqualTo(2);
        } finally {
            if (previous == null) System.clearProperty("spring.aot.enabled");
            else System.setProperty("spring.aot.enabled", previous);
        }
    }

    @Test
    void 잘못된_인자와_날짜없는_재집계는_거부한다() {
        // given & when & then
        for (String[] args : new String[][] {{"--ranking.rebuild=true"}, {"--ranking.rebuild=yes"},
                {"--ranking.base-date=bad"}, {"--ranking.base-date=2027-01-01"}, {"--unknown=secret"}}) {
            assertThatThrownBy(() -> WeeklyRankingOptions.parse(args, clock("2026-12-01T00:00:00Z")))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(WeeklyRankingBatchBootstrap.run(new String[]{"--ranking.rebuild=true"})).isEqualTo(2);
    }
}
