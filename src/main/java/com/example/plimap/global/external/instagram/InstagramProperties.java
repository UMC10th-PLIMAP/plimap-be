package com.example.plimap.global.external.instagram;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

// accountId·accessToken은 dev/prod에만 넣는다. 비어 있으면 동기화가 실패로 기록될 뿐 애플리케이션은 뜬다.
@ConfigurationProperties(prefix = "instagram.api")
public record InstagramProperties(
        URI baseUrl,
        String accountId,
        String accessToken,
        Duration connectTimeout,
        Duration readTimeout
) {

    public boolean configured() {
        return accountId != null && !accountId.isBlank() && accessToken != null && !accessToken.isBlank();
    }
}
