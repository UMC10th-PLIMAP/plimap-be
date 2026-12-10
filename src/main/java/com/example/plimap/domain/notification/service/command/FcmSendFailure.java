package com.example.plimap.domain.notification.service.command;

public class FcmSendFailure extends RuntimeException {

    public enum Reason {
        UNREGISTERED, INVALID_ARGUMENT, UNAVAILABLE, QUOTA_EXCEEDED, OTHER
    }

    private final Reason reason;

    public FcmSendFailure(Reason reason) {
        super("FCM send failed: " + reason);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
