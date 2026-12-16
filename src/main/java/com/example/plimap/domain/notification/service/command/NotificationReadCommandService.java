package com.example.plimap.domain.notification.service.command;

import java.time.Instant;

public interface NotificationReadCommandService {
    void markRead(Long memberId, Long notificationId);

    Instant markAllRead(Long memberId);
}
