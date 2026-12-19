package com.example.plimap.domain.notification.scheduler;

import com.example.plimap.domain.notification.service.command.ServiceNotificationCommandService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "plimap.notification", name = "service-enabled", havingValue = "true")
public class ServiceNotificationScheduler {
    private final ServiceNotificationCommandService notifications;

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public void processBatch() {
        notifications.processBatch();
    }
}
