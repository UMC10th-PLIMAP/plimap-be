package com.example.plimap.global.external.instagram;

import com.example.plimap.global.external.instagram.dto.InstagramMediaResponse;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

@Component
@RequiredArgsConstructor
public class InstagramMediaClient {

    static final String FIELDS = "id,caption,media_type,media_url,thumbnail_url,permalink,timestamp,"
            + "children{media_type,media_url,thumbnail_url}";
    private static final int PAGE_SIZE = 50;
    // ponytail: 최대 500개까지만 읽는다. 매거진 계정 게시물이 이보다 많아지면 늘린다.
    private static final int MAX_PAGES = 10;

    private final RestClient instagramRestClient;
    private final InstagramProperties properties;

    // 계정의 모든 게시물을 최신순으로 가져온다. 한 페이지라도 실패하면 예외를 던져 부분 결과로 지우지 않게 한다.
    public List<InstagramMediaResponse.Media> fetchAllMedia() {
        if (!properties.configured()) {
            throw new InstagramClientException("Instagram account id or access token is not configured");
        }
        List<InstagramMediaResponse.Media> media = new ArrayList<>();
        InstagramMediaResponse page = request(firstPageUri());
        for (int i = 1; ; i++) {
            media.addAll(page.data());
            String next = page.paging() == null ? null : page.paging().next();
            if (next == null || next.isBlank()) {
                return media;
            }
            if (i >= MAX_PAGES) {
                throw new InstagramClientException("Instagram media exceeds " + MAX_PAGES * PAGE_SIZE + " posts");
            }
            page = request(URI.create(next));
        }
    }

    private URI firstPageUri() {
        // fields의 중괄호가 URI 템플릿 변수로 해석되지 않도록 build() 뒤에 인코딩한다.
        return UriComponentsBuilder.fromUri(properties.baseUrl())
                .pathSegment(properties.accountId(), "media")
                .queryParam("fields", FIELDS)
                .queryParam("limit", PAGE_SIZE)
                .queryParam("access_token", properties.accessToken())
                .build()
                .encode()
                .toUri();
    }

    private InstagramMediaResponse request(URI uri) {
        try {
            InstagramMediaResponse response = instagramRestClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(InstagramMediaResponse.class);
            if (response == null) {
                throw new InstagramClientException("Instagram media API returned an empty response");
            }
            return response;
        } catch (RestClientResponseException exception) {
            // Graph API 오류 본문(error.message)은 토큰을 담지 않아 원인 파악용으로 남긴다.
            throw new InstagramClientException("Instagram media API responded " + exception.getStatusCode().value()
                    + ": " + exception.getResponseBodyAsString());
        } catch (RestClientException | HttpMessageConversionException exception) {
            // 이 예외 메시지에는 토큰이 담긴 요청 URL이 들어갈 수 있어 예외 종류만 남긴다.
            throw new InstagramClientException("Instagram media API request failed: "
                    + exception.getClass().getSimpleName());
        }
    }
}
