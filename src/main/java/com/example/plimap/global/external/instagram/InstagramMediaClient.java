package com.example.plimap.global.external.instagram;

import com.example.plimap.global.external.instagram.dto.InstagramImage;
import com.example.plimap.global.external.instagram.dto.InstagramMediaResponse;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

@Component
@RequiredArgsConstructor
public class InstagramMediaClient {

    static final String FIELDS = "id,caption,media_type,media_url,thumbnail_url,permalink,timestamp,like_count,"
            + "children{media_type,media_url,thumbnail_url}";
    private static final int PAGE_SIZE = 50;
    // ponytail: 최대 500개까지만 읽는다. 매거진 계정 게시물이 이보다 많아지면 늘린다.
    private static final int MAX_PAGES = 10;
    // Cloud Run 요청 제한(60초) 안에 수동 동기화가 끝나도록 전체 조회 시간을 제한한다.
    private static final Duration MAX_FETCH_TIME = Duration.ofSeconds(40);
    private static final int MAX_IMAGE_BYTES = 10 * 1024 * 1024;
    private static final Pattern GRAPH_ERROR_CODE = Pattern.compile("\"code\"\\s*:\\s*(\\d+)");

    private final RestClient instagramRestClient;
    private final InstagramProperties properties;

    // 계정의 모든 게시물을 최신순으로 가져온다. 한 페이지라도 실패하면 예외를 던져 부분 결과로 지우지 않게 한다.
    public List<InstagramMediaResponse.Media> fetchAllMedia() {
        if (!properties.configured()) {
            throw new InstagramClientException("Instagram account id or access token is not configured");
        }
        Instant deadline = Instant.now().plus(MAX_FETCH_TIME);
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
            if (Instant.now().isAfter(deadline)) {
                throw new InstagramClientException("Instagram media fetch exceeded " + MAX_FETCH_TIME.toSeconds() + "s");
            }
            page = request(nextPageUri(next));
        }
    }

    // 게시물 이미지를 CDN에서 내려받는다. 서명된 주소가 로그에 남지 않도록 예외에는 상태와 종류만 담는다.
    public InstagramImage downloadImage(String url) {
        try {
            return instagramRestClient.get().uri(URI.create(url)).exchange((request, response) -> {
                if (!response.getStatusCode().is2xxSuccessful()) {
                    throw new InstagramClientException(
                            "Instagram image download responded " + response.getStatusCode().value());
                }
                byte[] content = response.getBody().readNBytes(MAX_IMAGE_BYTES + 1);
                if (content.length == 0 || content.length > MAX_IMAGE_BYTES) {
                    throw new InstagramClientException("Instagram image size is out of range");
                }
                MediaType contentType = response.getHeaders().getContentType();
                if (contentType == null) {
                    throw new InstagramClientException("Instagram image has no content type");
                }
                return new InstagramImage(content, contentType);
            });
        } catch (RestClientException | IllegalArgumentException exception) {
            throw new InstagramClientException("Instagram image download failed: "
                    + exception.getClass().getSimpleName());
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

    // paging.next에는 토큰이 들어 있어, 잘못된 주소여도 원문을 예외 메시지에 남기지 않는다.
    private static URI nextPageUri(String next) {
        try {
            return URI.create(next);
        } catch (IllegalArgumentException exception) {
            throw new InstagramClientException("Instagram media API returned an invalid paging.next");
        }
    }

    private InstagramMediaResponse request(URI uri) {
        try {
            InstagramMediaResponse response = instagramRestClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(InstagramMediaResponse.class);
            // data가 빠진 응답을 빈 목록으로 보면 기존 게시물을 모두 지우게 된다. {"data":[]}만 빈 계정으로 본다.
            if (response == null || response.data() == null) {
                throw new InstagramClientException("Instagram media API returned no data");
            }
            return response;
        } catch (RestClientResponseException exception) {
            // 오류 본문은 그대로 남기지 않고 HTTP 상태와 Graph API 오류 코드만 남긴다.
            Matcher code = GRAPH_ERROR_CODE.matcher(exception.getResponseBodyAsString());
            throw new InstagramClientException("Instagram media API responded " + exception.getStatusCode().value()
                    + (code.find() ? " (code " + code.group(1) + ")" : ""));
        } catch (RestClientException | HttpMessageConversionException exception) {
            // 이 예외 메시지에는 토큰이 담긴 요청 URL이 들어갈 수 있어 예외 종류만 남긴다.
            throw new InstagramClientException("Instagram media API request failed: "
                    + exception.getClass().getSimpleName());
        }
    }
}
