package com.example.plimap.domain.notification.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.notification.entity.Notification;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.notification.repository.NotificationRepository;
import com.example.plimap.global.security.JwtUtil;
import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "springdoc.api-docs.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
class NotificationOpenApiIntegrationTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private MemberRepository members;
    @Autowired private NotificationRepository notifications;
    @Autowired private JwtUtil jwt;
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void 알림_목록_스키마와_명시적_예시에_actorCount를_노출한다() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode api = mapper.readTree(body);
        JsonNode content = api.path("paths").path("/api/v1/notifications").path("get")
                .path("responses").path("200").path("content").path("*/*");
        JsonNode root = resolve(api, content.path("schema"));
        JsonNode page = resolve(api, root.path("properties").path("result"));
        JsonNode item = resolve(api, page.path("properties").path("data").path("items"));
        assertThat(item.path("properties").has("actorCount"))
                .as("operation=%s", api.path("paths").path("/api/v1/notifications")).isTrue();
        assertThat(item.path("properties").path("actorCount").path("description").asText()).contains("단일", "null");
        assertThat(item.path("properties").has("todaySongId")).isTrue();
        assertThat(item.path("properties").has("reactionEmojiId")).isTrue();

        JsonNode example = content.path("example");
        if (example.isMissingNode()) {
            example = content.path("examples").elements().next().path("value");
        }
        if (example.isTextual()) {
            example = mapper.readTree(example.asText());
        }
        JsonNode data = example.path("result").path("data");
        assertThat(data.size()).isEqualTo(4);
        assertThat(data.get(0).path("actorCount").asInt()).isEqualTo(1);
        assertThat(data.get(1).path("actorCount").asInt()).isEqualTo(3);
        assertThat(data.get(2).path("actorCount").isNull()).isTrue();
        assertThat(data.get(3).path("type").asText()).isEqualTo("TODAY_SONG_REACTION");
        assertThat(data.get(3).path("todaySongId").asLong()).isEqualTo(123);
        assertThat(data.get(3).path("reactionEmojiId").asText()).isEqualTo("heart");
        assertThat(api.path("paths").path("/api/v1/notifications/subscribe").path("get")
                .path("description").asText()).contains("actorCount");
    }

    @Test
    void 신규_API와_필터를_OpenAPI에_노출한다() throws Exception {
        // when
        JsonNode api = mapper.readTree(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        // then
        assertThat(api.path("paths").path("/api/v1/notifications").path("get").path("parameters").toString())
                .contains("category", "ALL", "MAJOR", "SERVICE");
        assertThat(api.path("paths").path("/api/v1/notifications").path("get").path("description").asText())
                .contains("PIN_SAVED", "PIN_SAVE_MILESTONE", "WELCOME", "FIRST_PIN_REMINDER", "REPORT_RESOLVED",
                        "SUSPENSION_LIFTED", "배포 환경의 기능 설정")
                .doesNotContain("생성 예정", "후속 단계");
        assertThat(api.path("paths").path("/api/v1/notifications/{notificationId}/read").has("patch")).isTrue();
        assertThat(api.path("paths").path("/api/v1/notifications/read-all").has("patch")).isTrue();
        assertThat(api.path("paths").path("/api/v1/notifications/unread-count").has("get")).isTrue();
    }

    @Test
    void 필터_미지정과_주요_필터는_기존_목록을_유지하고_소식은_빈_목록이다() throws Exception {
        // given
        var fixture = fixture();

        // when / then
        for (String query : new String[]{"", "?category=ALL", "?category=MAJOR"}) {
            mockMvc.perform(get("/api/v1/notifications" + query).header("Authorization", fixture.bearer()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.result.data.length()").value(1));
        }
        mockMvc.perform(get("/api/v1/notifications?category=SERVICE").header("Authorization", fixture.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.data.length()").value(0));
        mockMvc.perform(get("/api/v1/notifications?category=UNKNOWN").header("Authorization", fixture.bearer()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_400_TYPE_MISMATCH"));
    }

    @Test
    void 개별_읽음은_멱등이며_미읽음수에_반영한다() throws Exception {
        // given
        var fixture = fixture();
        mockMvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", fixture.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.unreadCount").value(1));

        // when / then
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(patch("/api/v1/notifications/{id}/read", fixture.notificationId()).header("Authorization", fixture.bearer()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NOTIFICATION_READ_SUCCESS"))
                    .andExpect(jsonPath("$.result").doesNotExist());
        }
        mockMvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", fixture.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NOTIFICATION_UNREAD_COUNT_RETRIEVED_SUCCESS"))
                .andExpect(jsonPath("$.result.unreadCount").value(0));
    }

    @Test
    void 전체읽음은_UTC_기준시각을_반환하고_빈_대상에도_성공한다() throws Exception {
        // given
        var fixture = fixture();

        // when / then
        for (int i = 0; i < 2; i++) {
            String body = mockMvc.perform(patch("/api/v1/notifications/read-all").header("Authorization", fixture.bearer()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NOTIFICATION_ALL_READ_SUCCESS"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(Instant.parse(mapper.readTree(body).path("result").path("readThrough").asText())).isNotNull();
        }
        mockMvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", fixture.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.unreadCount").value(0));
    }

    @Test
    void 타인_알림과_없는_알림은_동일한_404이고_알림ID를_검증한다() throws Exception {
        // given
        var owner = fixture();
        var other = fixture();

        // when / then
        for (Long id : new Long[]{owner.notificationId(), Long.MAX_VALUE}) {
            mockMvc.perform(patch("/api/v1/notifications/{id}/read", id).header("Authorization", other.bearer()))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COMMON_404_NOT_FOUND"));
        }
        mockMvc.perform(patch("/api/v1/notifications/0/read").header("Authorization", owner.bearer()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_400_VALIDATION_FAILED"));
        mockMvc.perform(patch("/api/v1/notifications/abc/read").header("Authorization", owner.bearer()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_400_TYPE_MISMATCH"));
    }

    @Test
    void 신규_API는_미인증_요청을_거부한다() throws Exception {
        // when / then
        mockMvc.perform(get("/api/v1/notifications/unread-count"))
                .andExpect(status().isUnauthorized());
        // Bearer 형식으로 CSRF 제외 경로에서 인증 거부를 검증한다.
        mockMvc.perform(patch("/api/v1/notifications/1/read").header("Authorization", "Bearer invalid-mock"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/notifications/read-all").header("Authorization", "Bearer invalid-mock"))
                .andExpect(status().isUnauthorized());
    }

    private Fixture fixture() {
        Member recipient = members.save(Member.builder().nickname("수신" + UUID.randomUUID().toString().substring(0, 6)).build());
        Member actor = members.save(Member.builder().nickname("행위" + UUID.randomUUID().toString().substring(0, 6)).build());
        Notification notification = notifications.save(Notification.create(recipient, actor, null, NotificationType.FOLLOW));
        return new Fixture("Bearer " + jwt.createAccessToken(new AuthMember(recipient)), notification.getId());
    }

    @Test
    void 설정_API는_기본_ON과_부분변경을_명세대로_반환한다() throws Exception {
        // given
        var fixture = fixture();
        mockMvc.perform(get("/api/v1/notifications/settings").header("Authorization", fixture.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NOTIFICATION_SETTINGS_RETRIEVED_SUCCESS"))
                .andExpect(jsonPath("$.result.likeAndSaveEnabled").value(true)).andExpect(jsonPath("$.result.followEnabled").value(true));

        // when / then
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(patch("/api/v1/notifications/settings").header("Authorization", fixture.bearer())
                            .contentType("application/json").content("{\"likeAndSaveEnabled\":false}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("NOTIFICATION_SETTINGS_UPDATED_SUCCESS"))
                    .andExpect(jsonPath("$.result.likeAndSaveEnabled").value(false)).andExpect(jsonPath("$.result.followEnabled").value(true));
        }
        mockMvc.perform(get("/api/v1/notifications/settings").header("Authorization", fixture.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.likeAndSaveEnabled").value(false));
    }

    @Test
    void 설정_빈객체와_명시적_null과_잘못된_타입을_구분한다() throws Exception {
        // given
        var fixture = fixture();

        // when / then
        mockMvc.perform(patch("/api/v1/notifications/settings").header("Authorization", fixture.bearer())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_400_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("변경할 알림 설정을 하나 이상 입력해 주세요."));
        for (String body : new String[]{"{\"followEnabled\":null}", "{\"likeAndSaveEnabled\":null,\"followEnabled\":true}"}) {
            mockMvc.perform(patch("/api/v1/notifications/settings").header("Authorization", fixture.bearer())
                            .contentType("application/json").content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_400_VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.message").value("알림 설정은 null일 수 없습니다."));
        }
        for (String body : new String[]{"{\"followEnabled\":\"true\"}", "{\"followEnabled\":1}", "{"}) {
            mockMvc.perform(patch("/api/v1/notifications/settings").header("Authorization", fixture.bearer())
                            .contentType("application/json").content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_400_MALFORMED_JSON"));
        }
    }

    @Test
    void 설정은_인증회원에게만_적용하고_타인의_설정을_바꾸지_않는다() throws Exception {
        // given
        var own = fixture();
        var other = fixture();
        Long otherId = notifications.findById(other.notificationId()).orElseThrow().getRecipient().getId();

        // when
        mockMvc.perform(patch("/api/v1/notifications/settings").header("Authorization", own.bearer())
                        .contentType("application/json").content("{\"likeAndSaveEnabled\":false,\"memberId\":" + otherId + "}"))
                .andExpect(status().isOk());

        // then
        mockMvc.perform(get("/api/v1/notifications/settings").header("Authorization", other.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.likeAndSaveEnabled").value(true));
        mockMvc.perform(get("/api/v1/notifications/settings")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/notifications/settings").header("Authorization", "Bearer invalid-mock")
                .contentType("application/json").content("{\"followEnabled\":false}")).andExpect(status().isUnauthorized());
    }

    @Test
    void 설정_요청_스키마는_공개된_세_항목만_노출한다() throws Exception {
        // when
        JsonNode api = mapper.readTree(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode operation = api.path("paths").path("/api/v1/notifications/settings").path("patch");
        JsonNode request = resolve(api, operation.path("requestBody").path("content").path("application/json").path("schema"));

        // then
        assertThat(request.path("properties").size()).isEqualTo(3);
        assertThat(request.path("properties").has("likeAndSaveEnabled")).isTrue();
        assertThat(request.path("properties").has("followEnabled")).isTrue();
        assertThat(request.path("properties").has("todaySongReactionEnabled")).isTrue();
    }

    @Test
    void 개별읽음_성공은_Void_응답_스키마와_null_예시를_제공한다() throws Exception {
        // given
        JsonNode api = mapper.readTree(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        // when
        JsonNode content = api.path("paths").path("/api/v1/notifications/{notificationId}/read").path("patch")
                .path("responses").path("200").path("content").path("*/*");
        JsonNode root = resolve(api, content.path("schema"));

        // then
        assertThat(content.path("schema").path("$ref").asText()).endsWith("/ApiResponseVoid");
        assertThat(root.path("properties").has("isSuccess")).isTrue();
        assertThat(root.path("properties").has("code")).isTrue();
        assertThat(root.path("properties").has("message")).isTrue();
        JsonNode example = content.path("example");
        if (example.isMissingNode()) {
            example = content.path("examples").elements().next().path("value");
        }
        if (example.isTextual()) {
            example = mapper.readTree(example.asText());
        }
        assertThat(example.path("result").isNull()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "/api/v1/notifications/read-all,patch,readThrough,string,date-time",
            "/api/v1/notifications/unread-count,get,unreadCount,integer,int64"
    })
    void 읽음과_미읽음수_성공_응답의_실제_필드_스키마를_제공한다(
            String path, String method, String field, String type, String format) throws Exception {
        // given
        JsonNode api = mapper.readTree(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        // when
        JsonNode root = resolve(api, api.path("paths").path(path).path(method)
                .path("responses").path("200").path("content").path("*/*").path("schema"));
        JsonNode result = resolve(api, root.path("properties").path("result"));

        // then
        assertThat(result.path("properties").has(field)).as("%s %s", method, path).isTrue();
        assertThat(result.path("properties").path(field).path("type").asText()).isEqualTo(type);
        assertThat(result.path("properties").path(field).path("format").asText()).isEqualTo(format);
    }

    @ParameterizedTest
    @ValueSource(strings = {"get", "patch"})
    void 수신설정_조회와_변경_성공_스키마는_세_boolean_필드를_제공한다(String method) throws Exception {
        // given
        JsonNode api = mapper.readTree(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        // when
        JsonNode root = resolve(api, api.path("paths").path("/api/v1/notifications/settings").path(method)
                .path("responses").path("200").path("content").path("*/*").path("schema"));
        JsonNode result = resolve(api, root.path("properties").path("result"));

        // then
        assertThat(result.path("properties").size()).as("%s settings result", method).isEqualTo(3);
        assertThat(result.path("properties").path("likeAndSaveEnabled").path("type").asText()).isEqualTo("boolean");
        assertThat(result.path("properties").path("followEnabled").path("type").asText()).isEqualTo("boolean");
        assertThat(result.path("properties").path("todaySongReactionEnabled").path("type").asText()).isEqualTo("boolean");
    }

    private record Fixture(String bearer, Long notificationId) {}

    private JsonNode resolve(JsonNode api, JsonNode schema) {
        return schema.has("$ref") ? api.at(schema.path("$ref").asText().substring(1)) : schema;
    }
}
