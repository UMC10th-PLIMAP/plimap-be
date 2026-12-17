package com.example.plimap.domain.notification.service;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

public final class NotificationPushNightPolicy {
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final LocalTime START = LocalTime.of(21, 0);
    private static final LocalTime END = LocalTime.of(8, 0);

    private NotificationPushNightPolicy() {}

    public static Optional<Instant> releaseAt(Instant now) {
        ZonedDateTime local = now.atZone(KST);
        if (local.toLocalTime().isBefore(END)) {
            return Optional.of(local.toLocalDate().atTime(END).atZone(KST).toInstant());
        }
        if (!local.toLocalTime().isBefore(START)) {
            return Optional.of(local.toLocalDate().plusDays(1).atTime(END).atZone(KST).toInstant());
        }
        return Optional.empty();
    }

    public static Instant deadline(Instant release, boolean mandatory) {
        return release.atZone(KST).toLocalDate().atTime(mandatory ? 21 : 10, 0).atZone(KST).toInstant();
    }
}
