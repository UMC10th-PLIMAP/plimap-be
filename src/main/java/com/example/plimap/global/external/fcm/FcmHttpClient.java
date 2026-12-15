package com.example.plimap.global.external.fcm;

import com.example.plimap.domain.notification.service.command.FcmSendFailure;
import com.google.auth.oauth2.GoogleCredentials;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class FcmHttpClient {
    public static final Duration ATTEMPT_TIMEOUT = Duration.ofSeconds(20);
    private final CloseableHttpClient client;
    private final GoogleCredentials credentials;
    private final ExecutorService executor;
    private final URI endpoint;
    private final Duration timeout;

    public Response post(String json) {
        HttpPost request = new HttpPost(endpoint);
        long deadline = System.nanoTime() + timeout.toNanos();
        var task = executor.submit(() -> {
            credentials.refreshIfExpired();
            // ADC 갱신이 취소에 즉시 반응하지 않아도 나중에 메시지를 발송하지 않는다.
            if (request.isCancelled() || Thread.currentThread().isInterrupted() || System.nanoTime() >= deadline) {
                throw new TimeoutException();
            }
            request.setHeader("Authorization", "Bearer " + credentials.getAccessToken().getTokenValue());
            request.setEntity(new StringEntity(json, ContentType.APPLICATION_JSON));
            return client.execute(request, response -> {
                var retryAfter = response.getFirstHeader("Retry-After");
                return new Response(response.getCode(),
                        response.getEntity() == null ? "" : EntityUtils.toString(response.getEntity()),
                        retryAfter == null ? null : retryAfter.getValue());
            });
        });
        try {
            return task.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE);
        } catch (TimeoutException exception) {
            throw new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE);
        } catch (ExecutionException exception) {
            throw new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE);
        } finally {
            request.cancel();
            task.cancel(true);
        }
    }

    // 응답 본문에 토큰이 포함될 가능성이 있어 toString을 생성하지 않는다.
    @Getter
    @RequiredArgsConstructor
    public static class Response {
        private final int status;
        private final String body;
        private final String retryAfter;
    }
}
