package com.example.plimap.global.batch;

import com.example.plimap.domain.home.dto.WeeklyRankingResult;
import com.example.plimap.domain.home.service.command.WeeklyTrackRankingCommandService;
import java.time.Clock;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;

public final class WeeklyRankingBatchBootstrap {
    private WeeklyRankingBatchBootstrap() { }

    public static int run(String[] args) {
        long started = System.nanoTime();
        WeeklyRankingOptions options;
        try {
            if (Boolean.getBoolean("spring.aot.enabled")) {
                throw new IllegalArgumentException("Batch requires Spring AOT disabled");
            }
            options = WeeklyRankingOptions.parse(args, Clock.systemUTC());
        } catch (IllegalArgumentException exception) {
            System.err.println("event=WEEKLY_RANKING status=INVALID_CONFIGURATION cause="
                    + exception.getMessage());
            return 2;
        }
        var app = new SpringApplication(WeeklyRankingBatchConfiguration.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        app.setLogStartupInfo(false);
        try {
            WeeklyRankingResult result;
            try (var context = app.run("--spring.config.name=ranking-batch",
                    "--spring.main.web-application-type=none", "--spring.flyway.enabled=false",
                    "--spring.jpa.hibernate.ddl-auto=validate")) {
                result = context.getBean(WeeklyTrackRankingCommandService.class)
                        .aggregateAndSave(options.baseDate(), options.policy());
            }
            LoggerFactory.getLogger(WeeklyRankingBatchBootstrap.class).info(
                    "event=WEEKLY_RANKING baseDate={} policy={} status={} itemCount={} elapsedMs={}",
                    options.baseDate(), options.policy(), result.skipped() ? "SKIPPED_ALREADY_COMPLETED" : "SUCCEEDED",
                    result.itemCount(), (System.nanoTime() - started) / 1_000_000);
            return 0;
        } catch (RuntimeException exception) {
            // Exception messages can contain JDBC credentials; record only the failure type.
            Throwable cause = exception;
            while (cause.getCause() != null && cause.getCause() != cause) {
                cause = cause.getCause();
            }
            LoggerFactory.getLogger(WeeklyRankingBatchBootstrap.class).error(
                    "event=WEEKLY_RANKING baseDate={} policy={} status=FAILED itemCount=unknown cause={} rootCause={} elapsedMs={}",
                    options.baseDate(), options.policy(), exception.getClass().getSimpleName(), cause.getClass().getSimpleName(),
                    (System.nanoTime() - started) / 1_000_000);
            return 1;
        }
    }
}
