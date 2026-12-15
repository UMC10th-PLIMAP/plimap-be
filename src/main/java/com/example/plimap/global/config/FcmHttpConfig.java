package com.example.plimap.global.config;

import com.example.plimap.global.external.fcm.FcmHttpClient;
import com.google.auth.oauth2.GoogleCredentials;
import java.io.IOException;
import java.net.URI;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "plimap.fcm", name = "enabled", havingValue = "true")
public class FcmHttpConfig {
    @Bean(destroyMethod = "close")
    public CloseableHttpClient fcmHttpTransport() {
        var connections = PoolingHttpClientConnectionManagerBuilder.create()
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(Timeout.ofSeconds(5))
                        .setSocketTimeout(Timeout.ofSeconds(10)).build()).build();
        return HttpClients.custom().setConnectionManager(connections)
                .disableAutomaticRetries().disableRedirectHandling()
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setAuthenticationEnabled(false)
                        .setConnectionRequestTimeout(Timeout.ofSeconds(2))
                        .setResponseTimeout(Timeout.ofSeconds(10)).build())
                .build();
    }

    @Bean(destroyMethod = "shutdownNow")
    public ExecutorService fcmHttpExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }

    @Bean
    public FcmHttpClient fcmHttpClient(CloseableHttpClient fcmHttpTransport, ExecutorService fcmHttpExecutor,
                                     @Value("${plimap.fcm.project-id}") String projectId) throws IOException {
        if (!projectId.matches("[a-zA-Z0-9-]+")) {
            throw new IllegalStateException("Invalid FCM project ID");
        }
        var credentials = GoogleCredentials.getApplicationDefault()
                .createScoped("https://www.googleapis.com/auth/firebase.messaging");
        return new FcmHttpClient(fcmHttpTransport, credentials, fcmHttpExecutor,
                URI.create("https://fcm.googleapis.com/v1/projects/" + projectId + "/messages:send"),
                FcmHttpClient.ATTEMPT_TIMEOUT);
    }
}
