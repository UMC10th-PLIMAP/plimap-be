package com.example.plimap.domain.notification.enums;

import java.util.Set;

public enum NotificationCategory {
    ALL,
    MAJOR,
    SERVICE;

    public Set<NotificationType> types() {
        return switch (this) {
            case ALL -> Set.of(NotificationType.values());
            case MAJOR -> Set.of(NotificationType.FOLLOW, NotificationType.PIN_LIKED);
            case SERVICE -> Set.of();
        };
    }
}
