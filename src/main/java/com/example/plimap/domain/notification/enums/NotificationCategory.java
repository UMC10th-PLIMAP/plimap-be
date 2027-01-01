package com.example.plimap.domain.notification.enums;

import java.util.Set;

public enum NotificationCategory {
    ALL,
    MAJOR,
    SERVICE;

    public Set<NotificationType> types() {
        return switch (this) {
            case ALL -> Set.of(NotificationType.values());
            case MAJOR -> Set.of(NotificationType.FOLLOW, NotificationType.PIN_LIKED,
                    NotificationType.PIN_SAVED, NotificationType.PIN_SAVE_MILESTONE, NotificationType.TODAY_SONG_REACTION);
            case SERVICE -> Set.of(NotificationType.WELCOME, NotificationType.FIRST_PIN_REMINDER,
                    NotificationType.REPORT_RESOLVED, NotificationType.SUSPENSION_LIFTED);
        };
    }
}
