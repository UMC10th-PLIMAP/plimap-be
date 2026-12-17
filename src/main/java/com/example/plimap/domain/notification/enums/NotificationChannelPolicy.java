package com.example.plimap.domain.notification.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum NotificationChannelPolicy {
    PIN_CREATED(Channel.IN_APP),
    PIN_LIKED(Channel.BOTH),
    PIN_SAVED(Channel.BOTH),
    FOLLOW(Channel.BOTH),
    WELCOME(Channel.IN_APP),
    FIRST_PIN_REMINDER(Channel.IN_APP),
    REPORT_RESOLVED(Channel.IN_APP),
    SUSPENSION_LIFTED(Channel.IN_APP),
    SUSPENSION(Channel.PUSH),
    NIGHT_DIGEST(Channel.PUSH);

    private final Channel channel;

    public boolean createsPushCandidate() {
        return channel != Channel.IN_APP && this != NIGHT_DIGEST;
    }

    public static NotificationChannelPolicy forInAppType(NotificationType type) {
        return switch (type) {
            case PIN_CREATED -> PIN_CREATED;
            case PIN_LIKED -> PIN_LIKED;
            case FOLLOW -> FOLLOW;
        };
    }

    public enum Channel {
        IN_APP, PUSH, BOTH
    }
}
