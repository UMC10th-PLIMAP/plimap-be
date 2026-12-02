package com.example.plimap.global.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import com.example.plimap.domain.home.scheduler.WeeklyTrackRankingScheduler;
import com.example.plimap.domain.home.service.command.WeeklyTrackRankingCommandService;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class WeeklyRankingSchedulerProfileTest {
    @Test
    void 클라우드에서는_랭킹_스케줄러를_등록하지_않는다() {
        // given
        for (String profile : new String[]{"dev", "prod"}) {
            try (var context = new AnnotationConfigApplicationContext()) {
                context.getEnvironment().setActiveProfiles("local", profile);
                context.registerBean(WeeklyTrackRankingCommandService.class,
                        () -> mock(WeeklyTrackRankingCommandService.class));
                context.register(WeeklyTrackRankingScheduler.class);
                // when
                context.refresh();
                // then
                assertThat(context.getBeansOfType(WeeklyTrackRankingScheduler.class)).isEmpty();
            }
        }
    }

    @Test
    void 로컬에서는_기존_랭킹_스케줄러를_사용한다() {
        // given
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("local");
            context.registerBean(WeeklyTrackRankingCommandService.class,
                    () -> mock(WeeklyTrackRankingCommandService.class));
            context.register(WeeklyTrackRankingScheduler.class);
            // when
            context.refresh();
            // then
            assertThat(context.getBeansOfType(WeeklyTrackRankingScheduler.class)).hasSize(1);
        }
    }
}
