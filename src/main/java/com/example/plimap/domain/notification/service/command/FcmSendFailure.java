package com.example.plimap.domain.notification.service.command;

public class FcmSendFailure extends RuntimeException {

    public enum Reason {
        UNREGISTERED, INVALID_ARGUMENT, UNAVAILABLE, QUOTA_EXCEEDED, INTERNAL, OTHER
    }

    private final Reason reason;
    private final java.time.Instant retryAfter;

    public FcmSendFailure(Reason reason) {
        this(reason, null);
    }

    public FcmSendFailure(Reason reason, java.time.Instant retryAfter) {
        super("FCM send failed: " + reason);
        this.reason = reason;
        this.retryAfter = retryAfter;
    }

    public java.time.Instant getRetryAfter() {
        return retryAfter;
    }

    public Reason getReason() {
        return reason;
    }
}
