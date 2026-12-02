package com.example.plimap.domain.home.scheduler;

import com.example.plimap.domain.home.dto.WeeklyTrackRankingPeriod;
import com.example.plimap.domain.home.service.command.WeeklyTrackRankingCommandService;
import java.time.Clock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

@Slf4j
@Component
@Profile("local & !dev & !prod")
public class WeeklyTrackRankingScheduler {

    private final WeeklyTrackRankingCommandService commandService;
    private final Clock clock;

    @Autowired
    public WeeklyTrackRankingScheduler(WeeklyTrackRankingCommandService commandService) {
        this(commandService, Clock.systemUTC());
    }

    WeeklyTrackRankingScheduler(WeeklyTrackRankingCommandService commandService, Clock clock) {
        this.commandService = commandService;
        this.clock = clock;
    }

    @Scheduled(cron = "0 0 0 * * *", zone = "Asia/Seoul")
    public void run() {
        var baseDate = WeeklyTrackRankingPeriod.baseDateAt(clock.instant());
        try {
            int itemCount = commandService.aggregateAndSave(baseDate);
            // 프록시 호출이 반환된 뒤 기록하므로 커밋 실패를 성공으로 기록하지 않는다.
            log.info("Weekly track ranking succeeded: baseDate={}, itemCount={}", baseDate, itemCount);
        } catch (RuntimeException exception) {
            log.error("Weekly track ranking failed: baseDate={}", baseDate, exception);
            throw exception;
        }
    }
}
