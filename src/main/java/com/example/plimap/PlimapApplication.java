package com.example.plimap;

import com.example.plimap.global.config.SpringAotRuntimeValidator;
import com.example.plimap.global.monitoring.StartupMonitoringListener;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class PlimapApplication {

    public static void main(String[] args) {
        String mode = System.getenv().getOrDefault("PLIMAP_EXECUTION_MODE", "api");
        if (mode.equals("weekly-ranking")) {
            System.exit(com.example.plimap.global.batch.WeeklyRankingBatchBootstrap.run(args));
            return;
        }
        if (!mode.equals("api")) {
            System.err.println("Invalid PLIMAP_EXECUTION_MODE");
            System.exit(2);
            return;
        }
        long startedAtNanos = System.nanoTime();
        SpringApplication application = new SpringApplication(PlimapApplication.class);
        application.addListeners(new SpringAotRuntimeValidator());
        application.addListeners(new StartupMonitoringListener(startedAtNanos));
        application.run(args);
    }

}
