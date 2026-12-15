package com.example.plimap.domain.notification.service;

import java.time.Duration;
import java.time.Instant;

public final class NotificationRetentionPolicy {
    private static final Duration RETENTION = Duration.ofDays(30);

    private NotificationRetentionPolicy() {}

    public static Instant cutoff(Instant now) {
        return now.minus(RETENTION);
    }
}
