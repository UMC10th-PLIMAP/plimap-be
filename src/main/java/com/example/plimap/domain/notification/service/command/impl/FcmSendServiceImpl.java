package com.example.plimap.domain.notification.service.command.impl;

import com.example.plimap.domain.notification.service.command.FcmSendFailure;
import com.example.plimap.domain.notification.service.command.FcmSendService;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "plimap.fcm", name = "enabled", havingValue = "true")
public class FcmSendServiceImpl implements FcmSendService {

    private final FirebaseMessaging firebaseMessaging;

    @Override
    public String send(String token, String title, String body, Map<String, String> data) {
        Message message = Message.builder()
                .setToken(token)
                .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                .putAllData(data)
                .build();
        try {
            return firebaseMessaging.send(message);
        } catch (FirebaseMessagingException e) {
            FcmSendFailure.Reason reason = reasonOf(e.getMessagingErrorCode());
            if (reason == FcmSendFailure.Reason.OTHER && e.getHttpResponse() != null) {
                reason = switch (e.getHttpResponse().getStatusCode()) {
                    case 500 -> FcmSendFailure.Reason.INTERNAL;
                    case 429 -> FcmSendFailure.Reason.QUOTA_EXCEEDED;
                    case 503 -> FcmSendFailure.Reason.UNAVAILABLE;
                    default -> reason;
                };
            }
            throw new FcmSendFailure(reason, retryAfter(e));
        }
    }

    private FcmSendFailure.Reason reasonOf(MessagingErrorCode code) {
        if (code == null) {
            return FcmSendFailure.Reason.OTHER;
        }
        return switch (code) {
            case UNREGISTERED -> FcmSendFailure.Reason.UNREGISTERED;
            case INVALID_ARGUMENT -> FcmSendFailure.Reason.INVALID_ARGUMENT;
            case UNAVAILABLE -> FcmSendFailure.Reason.UNAVAILABLE;
            case QUOTA_EXCEEDED -> FcmSendFailure.Reason.QUOTA_EXCEEDED;
            case INTERNAL -> FcmSendFailure.Reason.INTERNAL;
            default -> FcmSendFailure.Reason.OTHER;
        };
    }

    private java.time.Instant retryAfter(FirebaseMessagingException exception) {
        if (exception.getHttpResponse() == null) {
            return null;
        }
        Object header = exception.getHttpResponse().getHeaders().entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase("Retry-After"))
                .map(Map.Entry::getValue).findFirst().orElse(null);
        String value = header instanceof java.util.List<?> values
                ? (values.isEmpty() ? null : String.valueOf(values.getFirst()))
                : (header == null ? null : String.valueOf(header));
        if (value == null) {
            return null;
        }
        try {
            if (value.trim().matches("[0-9]+")) {
                return java.time.Instant.now().plusSeconds(Long.parseLong(value.trim()));
            }
            return java.time.ZonedDateTime.parse(value.trim(),
                    java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (java.time.DateTimeException | NumberFormatException exceptionIgnored) {
            return null;
        }
    }
}
