package com.example.plimap.global.batch;

import static org.assertj.core.api.Assertions.*;
import com.example.plimap.domain.home.dto.WeeklyRankingPolicy;
import com.example.plimap.domain.home.service.command.WeeklyTrackRankingCommandService;
import java.time.LocalDate;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

class WeeklyRankingContextTest {
    @Test
    void API_설정없이_최소_컨텍스트로_실행하고_풀을_종료한다() {
        // given: migrations only provision the disposable test DB, not the batch context.
        try (var db = new PostgreSQLContainer(DockerImageName.parse("postgis/postgis:17-3.5")
                .asCompatibleSubstituteFor("postgres"))) {
            db.start();
            Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                    .locations("classpath:db/migration").load().migrate();
            var app = new SpringApplication(WeeklyRankingBatchConfiguration.class);
            app.setWebApplicationType(WebApplicationType.NONE);
            com.zaxxer.hikari.HikariDataSource pool;
            // when
            try (var context = app.run("--spring.config.name=ranking-batch",
                    "--spring.datasource.url=" + db.getJdbcUrl(),
                    "--spring.datasource.username=" + db.getUsername(),
                    "--spring.datasource.password=" + db.getPassword())) {
                pool = context.getBean(com.zaxxer.hikari.HikariDataSource.class);
                var service = context.getBean(WeeklyTrackRankingCommandService.class);
                assertThat(service.aggregateAndSave(LocalDate.of(2026, 11, 20), WeeklyRankingPolicy.IF_ABSENT).skipped()).isFalse();
                assertThat(service.aggregateAndSave(LocalDate.of(2026, 11, 20), WeeklyRankingPolicy.IF_ABSENT).skipped()).isTrue();
                assertThat(context.getBeansOfType(Flyway.class)).isEmpty();
                assertThat(context.getBeansOfType(org.springframework.security.web.SecurityFilterChain.class)).isEmpty();
                assertThat(context).isNotInstanceOf(org.springframework.web.context.WebApplicationContext.class);
                assertThat(context.getBeanDefinitionNames()).noneMatch(name ->
                        name.toLowerCase().contains("redis") || name.contains("Scheduler")
                        || name.contains("Controller") || name.contains("Storage"));
            }
            // then
            assertThat(pool.isClosed()).isTrue();
        }
    }
}
