package com.example.plimap.domain.notification.service.command;

import java.util.Map;

public interface FcmSendService {

    /** Returns the FCM message ID after the server accepts the request. */
    String send(String token, String title, String body, Map<String, String> data);
}
