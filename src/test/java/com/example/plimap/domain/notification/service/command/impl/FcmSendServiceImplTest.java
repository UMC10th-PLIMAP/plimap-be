package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.plimap.domain.notification.service.command.FcmSendFailure;
import com.example.plimap.global.config.FcmHttpConfig;
import com.example.plimap.global.external.fcm.FcmHttpClient;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FcmSendServiceImplTest {

    @Test
    void 단일_POST로_메시지를_보내고_수락_ID를_반환한다() throws Exception {
        try (var fixture = new Fixture(200, """
                {"name":"projects/mock/messages/123"}
                """, null)) {
            assertThat(fixture.service().send("mock-token", "제목", "본문", Map.of("pinId", "42")))
                    .isEqualTo("projects/mock/messages/123");
            assertThat(fixture.requests.get()).isEqualTo(1);
            var message = new com.fasterxml.jackson.databind.ObjectMapper().readTree(fixture.body.get()).path("message");
            assertThat(message.path("token").asText()).isEqualTo("mock-token");
            assertThat(message.path("data").path("pinId").asText()).isEqualTo("42");
        }
    }

    @ParameterizedTest
    @CsvSource({"500,INTERNAL", "429,QUOTA_EXCEEDED", "503,UNAVAILABLE", "401,OTHER", "403,OTHER", "404,OTHER", "400,INVALID_ARGUMENT", "302,OTHER"})
    void 오류와_리다이렉트에서도_POST는_한번만_수행한다(int status, String reason) throws Exception {
        try (var fixture = new Fixture(status, "{}", "120")) {
            assertThatThrownBy(() -> fixture.service().send("mock-token", "제목", "본문", Map.of()))
                    .isInstanceOfSatisfying(FcmSendFailure.class, failure -> {
                        assertThat(failure.getReason().name()).isEqualTo(reason);
                        assertThat(failure.getRetryAfterSeconds()).isEqualTo(120);
                        assertThat(failure.getRetryAfter()).isNull();
                        assertThat(failure.getCause()).isNull();
                    });
            assertThat(fixture.requests.get()).isEqualTo(1);
        }
    }

    @Test
    void UNREGISTERED_상세_오류를_구분한다() throws Exception {
        try (var fixture = new Fixture(404, """
                {"error":{"status":"NOT_FOUND","details":[
                {"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError","errorCode":"UNREGISTERED"}]}}
                """, null)) {
            assertThatThrownBy(() -> fixture.service().send("mock-token", "제목", "본문", Map.of()))
                    .isInstanceOfSatisfying(FcmSendFailure.class,
                            failure -> assertThat(failure.getReason()).isEqualTo(FcmSendFailure.Reason.UNREGISTERED));
        }
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"Wed, 16 Dec 2026 08:00:00 GMT", "invalid", "-1"})
    void RetryAfter_날짜와_잘못된_헤더를_처리한다(String value) throws Exception {
        try (var fixture = new Fixture(503, "{}", value)) {
            assertThatThrownBy(() -> fixture.service().send("mock-token", "제목", "본문", Map.of()))
                    .isInstanceOfSatisfying(FcmSendFailure.class, failure -> assertThat(failure.getRetryAfter())
                            .isEqualTo(value.startsWith("Wed") ? Instant.parse("2026-12-16T08:00:00Z") : null));
            assertThat(fixture.requests.get()).isEqualTo(1);
        }
    }

    @Test
    void 전체_시도_제한이_응답_대기를_취소하고_재전송하지_않는다() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        try (var fixture = new Fixture(200, """
                {"name":"late"}
                """, null)) {
            fixture.release = release;
            long started = System.nanoTime();
            assertThatThrownBy(() -> fixture.service(Duration.ofSeconds(1))
                    .send("mock-token", "제목", "본문", Map.of())).isInstanceOf(FcmSendFailure.class);
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
            assertThat(fixture.requests.get()).isEqualTo(1);
        } finally {
            release.countDown();
        }
    }

    @Test
    void ADC_갱신이_시간제한을_넘기면_늦게_완료돼도_POST하지_않는다() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(1);
        var credentials = org.mockito.Mockito.mock(GoogleCredentials.class);
        org.mockito.Mockito.doAnswer(call -> {
            // 인증 라이브러리가 interrupt에 즉시 반응하지 않는 상황을 재현한다.
            while (release.getCount() > 0) {
                try {
                    release.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    // 테스트에서만 취소를 무시한다.
                }
            }
            completed.countDown();
            return null;
        }).when(credentials).refreshIfExpired();
        try (var fixture = new Fixture(200, "{}", null)) {
            var client = new FcmHttpClient(fixture.transport, credentials, fixture.executor,
                    URI.create("http://127.0.0.1:" + fixture.server.getAddress().getPort() + "/messages:send"),
                    Duration.ofMillis(200));
            assertThatThrownBy(() -> client.post("{}")).isInstanceOf(FcmSendFailure.class);
            release.countDown();
            assertThat(completed.await(3, TimeUnit.SECONDS)).isTrue();
            fixture.executor.shutdown();
            assertThat(fixture.executor.awaitTermination(3, TimeUnit.SECONDS)).isTrue();
            assertThat(fixture.requests.get()).isZero();
        } finally {
            release.countDown();
        }
    }

    private static class Fixture implements AutoCloseable {
        final HttpServer server;
        final java.util.concurrent.ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        final org.apache.hc.client5.http.impl.classic.CloseableHttpClient transport = new FcmHttpConfig().fcmHttpTransport();
        final AtomicInteger requests = new AtomicInteger();
        final AtomicReference<String> body = new AtomicReference<>();
        volatile CountDownLatch release;

        Fixture(int status, String response, String retryAfter) throws Exception {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(executor);
            server.createContext("/", exchange -> {
                requests.incrementAndGet();
                body.set(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                if (release != null) {
                    try {
                        release.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                    }
                }
                if (retryAfter != null) {
                    exchange.getResponseHeaders().set("Retry-After", retryAfter);
                }
                exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + server.getAddress().getPort() + "/redirect");
                byte[] bytes = response.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
        }

        FcmSendServiceImpl service() {
            return service(Duration.ofSeconds(5));
        }

        FcmSendServiceImpl service(Duration timeout) {
            var credentials = GoogleCredentials.create(new AccessToken("mock-only", new Date(System.currentTimeMillis() + 3600000)));
            return new FcmSendServiceImpl(new FcmHttpClient(transport, credentials, executor,
                    URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/messages:send"), timeout));
        }

        @Override
        public void close() throws Exception {
            if (release != null) {
                release.countDown();
            }
            server.stop(0);
            executor.shutdownNow();
            transport.close();
        }
    }
}
