package com.example.plimap.domain.notification.service.command;

public class FcmSendFailure extends RuntimeException {

    public enum Reason {
        UNREGISTERED, INVALID_ARGUMENT, UNAVAILABLE, QUOTA_EXCEEDED, INTERNAL, OTHER
    }

    private final Reason reason;
    private final java.time.Instant retryAfter;
    private final long retryAfterSeconds;

    public FcmSendFailure(Reason reason) {
        this(reason, null);
    }

    public FcmSendFailure(Reason reason, java.time.Instant retryAfter) {
        this(reason, retryAfter, 0);
    }

    public static FcmSendFailure withRetryDelay(Reason reason, long seconds) {
        return new FcmSendFailure(reason, null, seconds);
    }

    private FcmSendFailure(Reason reason, java.time.Instant retryAfter, long retryAfterSeconds) {
        super("FCM send failed: " + reason);
        this.reason = reason;
        this.retryAfter = retryAfter;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public java.time.Instant getRetryAfter() {
        return retryAfter;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    public Reason getReason() {
        return reason;
    }
}
