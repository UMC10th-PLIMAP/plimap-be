package com.example.plimap.domain.home.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.home.service.command.WeeklyTrackRankingCommandService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.scheduling.annotation.Scheduled;

@ExtendWith(OutputCaptureExtension.class)
class WeeklyTrackRankingSchedulerTest {

    private final WeeklyTrackRankingCommandService service = mock(WeeklyTrackRankingCommandService.class);
    private final WeeklyTrackRankingScheduler scheduler = new WeeklyTrackRankingScheduler(service,
            Clock.fixed(Instant.parse("2026-11-28T15:00:00Z"), ZoneId.of("America/Los_Angeles")));

    @Test
    void 서버시간대와_무관하게_KST_전날로_배치를_실행하고_성공을_기록한다(CapturedOutput output) throws Exception {
        // given
        when(service.aggregateAndSave(LocalDate.of(2026, 11, 28))).thenReturn(3);

        // when
        scheduler.run();

        // then
        verify(service).aggregateAndSave(LocalDate.of(2026, 11, 28));
        assertThat(output).contains("succeeded: baseDate=2026-11-28, itemCount=3");
        var annotation = WeeklyTrackRankingScheduler.class.getMethod("run").getAnnotation(Scheduled.class);
        assertThat(annotation.cron()).isEqualTo("0 0 0 * * *");
        assertThat(annotation.zone()).isEqualTo("Asia/Seoul");
    }

    @Test
    void 트랜잭션_호출이_실패하면_실패만_기록하고_재시도하지_않는다(CapturedOutput output) {
        // given
        var failure = new IllegalStateException("test failure");
        when(service.aggregateAndSave(LocalDate.of(2026, 11, 28))).thenThrow(failure);

        // when & then
        assertThatThrownBy(scheduler::run).isSameAs(failure);
        assertThat(output).contains("failed: baseDate=2026-11-28").doesNotContain("succeeded:");
        verify(service).aggregateAndSave(LocalDate.of(2026, 11, 28));
    }
}
