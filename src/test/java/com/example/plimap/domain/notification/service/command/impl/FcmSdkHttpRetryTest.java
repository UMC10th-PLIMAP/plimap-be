package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FcmSdkHttpRetryTest {
    @Test
    void 공개_Transport로_SDK의_503_내부_재시도를_재현한다() {
        AtomicInteger calls = new AtomicInteger();
        HttpTransport transport = new HttpTransport() {
            @Override
            protected LowLevelHttpRequest buildRequest(String method, String url) {
                calls.incrementAndGet();
                return new MockLowLevelHttpRequest(url).setResponse(new MockLowLevelHttpResponse()
                        .setStatusCode(503).setContentType("application/json")
                        .setContent("{\"error\":{\"code\":503,\"status\":\"UNAVAILABLE\",\"message\":\"mock\"}}")
                        .addHeader("Retry-After", "0"));
            }
        };
        FirebaseApp app = FirebaseApp.initializeApp(FirebaseOptions.builder()
                .setProjectId("mock-project")
                .setCredentials(GoogleCredentials.create(new AccessToken("mock-only",
                        new Date(System.currentTimeMillis() + 3600000))))
                .setHttpTransport(transport).build(), "retry-test-" + UUID.randomUUID());
        try {
            assertThatThrownBy(() -> FirebaseMessaging.getInstance(app).send(
                    Message.builder().setToken("mock-token").build())).isInstanceOf(FirebaseMessagingException.class);
            assertThat(calls.get()).isEqualTo(5);
        } finally {
            app.delete();
        }
    }
}
