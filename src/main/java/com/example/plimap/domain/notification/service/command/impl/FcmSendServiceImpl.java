package com.example.plimap.domain.notification.service.command.impl;

import com.example.plimap.domain.notification.service.command.FcmSendFailure;
import com.example.plimap.domain.notification.service.command.FcmSendService;
import com.example.plimap.global.external.fcm.FcmHttpClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "plimap.fcm", name = "enabled", havingValue = "true")
public class FcmSendServiceImpl implements FcmSendService {
    private final FcmHttpClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public String send(String token, String title, String body, Map<String, String> data) {
        String json;
        try {
            json = mapper.writeValueAsString(Map.of("message",
                    Map.of("token", token, "notification", Map.of("title", title, "body", body), "data", data)));
        } catch (JsonProcessingException | IllegalArgumentException exception) {
            throw new FcmSendFailure(FcmSendFailure.Reason.INVALID_ARGUMENT);
        }
        FcmHttpClient.Response response = client.post(json);
        JsonNode parsed;
        try {
            parsed = mapper.readTree(response.getBody());
        } catch (JsonProcessingException exception) {
            parsed = mapper.createObjectNode();
        }
        if (parsed == null) {
            parsed = mapper.createObjectNode();
        }
        if (response.getStatus() == 200 && parsed.path("name").isTextual() && !parsed.path("name").asText().isBlank()) {
            return parsed.path("name").asText();
        }
        throw new FcmSendFailure(reasonOf(response.getStatus(), parsed.path("error")),
                retryAfter(response.getRetryAfter()));
    }

    private FcmSendFailure.Reason reasonOf(int status, JsonNode error) {
        String code = error.path("status").asText();
        for (JsonNode detail : error.path("details")) {
            if ("type.googleapis.com/google.firebase.fcm.v1.FcmError".equals(detail.path("@type").asText())) {
                code = detail.path("errorCode").asText();
            }
        }
        return switch (code) {
            case "UNREGISTERED" -> FcmSendFailure.Reason.UNREGISTERED;
            case "INVALID_ARGUMENT" -> FcmSendFailure.Reason.INVALID_ARGUMENT;
            default -> switch (status) {
                case 400 -> FcmSendFailure.Reason.INVALID_ARGUMENT;
                case 429 -> FcmSendFailure.Reason.QUOTA_EXCEEDED;
                case 500 -> FcmSendFailure.Reason.INTERNAL;
                case 503 -> FcmSendFailure.Reason.UNAVAILABLE;
                default -> FcmSendFailure.Reason.OTHER;
            };
        };
    }

    private Instant retryAfter(String value) {
        if (value == null) {
            return null;
        }
        try {
            if (value.trim().matches("[0-9]+")) {
                return Instant.now().plusSeconds(Long.parseLong(value.trim()));
            }
            return ZonedDateTime.parse(value.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (DateTimeException | NumberFormatException exception) {
            return null;
        }
    }
}
