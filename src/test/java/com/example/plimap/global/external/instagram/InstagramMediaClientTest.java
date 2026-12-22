package com.example.plimap.global.external.instagram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.plimap.global.external.instagram.dto.InstagramImage;
import com.example.plimap.global.external.instagram.dto.InstagramMediaResponse;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class InstagramMediaClientTest {

    private static final String NEXT_URL = "https://graph.test/v1/17841/media?after=CURSOR";

    private MockRestServiceServer server;
    private RestClient restClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        restClient = builder.build();
    }

    @Test
    void 다음_페이지를_따라가며_모든_게시물을_가져온다() {
        // given
        server.expect(once(), requestTo(containsString("https://graph.test/17841/media?fields=")))
                .andExpect(requestTo(containsString("like_count,children%7Bmedia_type,media_url,thumbnail_url%7D")))
                .andExpect(queryParam("limit", "50"))
                .andExpect(queryParam("access_token", "token"))
                .andRespond(withSuccess("""
                        {"data":[{"id":"1","caption":"- 첫 글","media_type":"CAROUSEL_ALBUM",
                          "media_url":"https://cdn.test/1.jpg","permalink":"https://www.instagram.com/p/1/",
                          "timestamp":"2026-12-17T10:00:00+0000","like_count":7,
                          "children":{"data":[{"media_type":"IMAGE","media_url":"https://cdn.test/1-1.jpg"}]}}],
                         "paging":{"next":"%s"}}
                        """.formatted(NEXT_URL), MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(NEXT_URL))
                .andRespond(withSuccess("""
                        {"data":[{"id":"2","media_type":"VIDEO","thumbnail_url":"https://cdn.test/2.jpg",
                          "permalink":"https://www.instagram.com/p/2/","timestamp":"2026-12-16T10:00:00+0000"}],
                         "paging":{}}
                        """, MediaType.APPLICATION_JSON));

        // when
        List<InstagramMediaResponse.Media> media = client("17841", "token").fetchAllMedia();

        // then
        server.verify();
        assertThat(media).extracting(InstagramMediaResponse.Media::id).containsExactly("1", "2");
        assertThat(media.get(0).mediaType()).isEqualTo("CAROUSEL_ALBUM");
        assertThat(media.get(0).likeCount()).isEqualTo(7);
        assertThat(media.get(1).likeCount()).isNull();
        assertThat(media.get(0).children().data().get(0).mediaUrl()).isEqualTo("https://cdn.test/1-1.jpg");
        assertThat(media.get(1).thumbnailUrl()).isEqualTo("https://cdn.test/2.jpg");
    }

    @Test
    void 이미지를_내려받는다() {
        // given
        server.expect(once(), requestTo("https://cdn.test/1.jpg?sig=a%2Bb"))
                .andRespond(withSuccess(new byte[]{1, 2}, MediaType.IMAGE_JPEG));

        // when
        InstagramImage image = client("17841", "token").downloadImage("https://cdn.test/1.jpg?sig=a%2Bb");

        // then
        server.verify();
        assertThat(image.content()).containsExactly(1, 2);
        assertThat(image.contentType()).isEqualTo(MediaType.IMAGE_JPEG);
    }

    @Test
    void 이미지_다운로드_실패는_서명된_주소를_남기지_않는다() {
        // given
        server.expect(once(), requestTo("https://cdn.test/1.jpg?sig=secret"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));

        // when & then
        assertThatThrownBy(() -> client("17841", "token").downloadImage("https://cdn.test/1.jpg?sig=secret"))
                .isInstanceOf(InstagramClientException.class)
                .hasMessageContaining("403")
                .hasMessageNotContaining("secret");
    }

    @Test
    void 토큰이_없으면_호출하지_않고_실패한다() {
        // when & then
        assertThatThrownBy(() -> client("17841", "").fetchAllMedia())
                .isInstanceOf(InstagramClientException.class)
                .hasMessageContaining("not configured");
        server.verify();
    }

    @Test
    void 오류_응답은_상태와_Graph_오류_코드만_남기고_본문은_남기지_않는다() {
        // given: 오류 본문에 토큰이 섞여 와도 남기지 않는다.
        server.expect(once(), requestTo(containsString("/17841/media")))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"Invalid token secret-token\",\"code\":190}}"));

        // when & then
        assertThatThrownBy(() -> client("17841", "secret-token").fetchAllMedia())
                .isInstanceOf(InstagramClientException.class)
                .hasMessage("Instagram media API responded 400 (code 190)");
    }

    @Test
    void data가_빠진_응답은_빈_계정으로_보지_않고_실패한다() {
        // given
        server.expect(once(), requestTo(containsString("/17841/media")))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        // when & then
        assertThatThrownBy(() -> client("17841", "token").fetchAllMedia())
                .isInstanceOf(InstagramClientException.class)
                .hasMessageContaining("no data");
    }

    @Test
    void 잘못된_다음_페이지_주소는_토큰을_남기지_않고_실패한다() {
        // given
        server.expect(once(), requestTo(containsString("/17841/media")))
                .andRespond(withSuccess("{\"data\":[],\"paging\":{\"next\":\"https://graph.test/x?access_token=secret-token& bad\"}}",
                        MediaType.APPLICATION_JSON));

        // when & then
        assertThatThrownBy(() -> client("17841", "secret-token").fetchAllMedia())
                .isInstanceOf(InstagramClientException.class)
                .message().satisfies(message -> assertThat(message).doesNotContain("secret-token"));
    }

    private InstagramMediaClient client(String accountId, String token) {
        InstagramProperties properties = new InstagramProperties(URI.create("https://graph.test"), accountId, token,
                Duration.ofSeconds(1), Duration.ofSeconds(1));
        return new InstagramMediaClient(restClient, properties);
    }
}
