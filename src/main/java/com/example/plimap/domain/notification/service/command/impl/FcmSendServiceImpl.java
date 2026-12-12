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
            throw new FcmSendFailure(reasonOf(e.getMessagingErrorCode()));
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
            default -> FcmSendFailure.Reason.OTHER;
        };
    }
}
