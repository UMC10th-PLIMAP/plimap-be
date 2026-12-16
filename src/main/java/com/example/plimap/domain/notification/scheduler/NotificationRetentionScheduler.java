package com.example.plimap.domain.notification.scheduler;

import com.example.plimap.domain.notification.service.command.NotificationRetentionService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class NotificationRetentionScheduler {
    private final NotificationRetentionService retention;

    @Scheduled(initialDelay = 60000, fixedDelay = 60000)
    public void deleteExpiredNotifications() {
        retention.deleteExpiredBatch();
    }
}
