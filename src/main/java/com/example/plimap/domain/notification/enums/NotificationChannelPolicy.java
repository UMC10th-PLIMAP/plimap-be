package com.example.plimap.domain.notification.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum NotificationChannelPolicy {
    PIN_CREATED(Channel.IN_APP),
    PIN_LIKED(Channel.BOTH),
    PIN_SAVED(Channel.BOTH),
    PIN_SAVE_MILESTONE(Channel.BOTH),
    TODAY_SONG_REACTION(Channel.BOTH),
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

    public boolean joinsNightDigest() {
        return this == PIN_LIKED || this == FOLLOW || this == PIN_SAVED || this == PIN_SAVE_MILESTONE
                || this == TODAY_SONG_REACTION;
    }

    public static NotificationChannelPolicy forInAppType(NotificationType type) {
        return switch (type) {
            case PIN_CREATED -> PIN_CREATED;
            case PIN_LIKED -> PIN_LIKED;
            case FOLLOW -> FOLLOW;
            case PIN_SAVED -> PIN_SAVED;
            case PIN_SAVE_MILESTONE -> PIN_SAVE_MILESTONE;
            case TODAY_SONG_REACTION -> TODAY_SONG_REACTION;
            case WELCOME -> WELCOME;
            case FIRST_PIN_REMINDER -> FIRST_PIN_REMINDER;
            case REPORT_RESOLVED -> REPORT_RESOLVED;
            case SUSPENSION_LIFTED -> SUSPENSION_LIFTED;
        };
    }

    public enum Channel {
        IN_APP, PUSH, BOTH
    }
}
