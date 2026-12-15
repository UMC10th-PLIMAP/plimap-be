package com.example.plimap.domain.notification.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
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

        JsonNode example = content.path("example");
        if (example.isMissingNode()) {
            example = content.path("examples").elements().next().path("value");
        }
        if (example.isTextual()) {
            example = mapper.readTree(example.asText());
        }
        JsonNode data = example.path("result").path("data");
        assertThat(data.size()).isEqualTo(3);
        assertThat(data.get(0).path("actorCount").asInt()).isEqualTo(1);
        assertThat(data.get(1).path("actorCount").asInt()).isEqualTo(3);
        assertThat(data.get(2).path("actorCount").isNull()).isTrue();
        assertThat(api.path("paths").path("/api/v1/notifications/subscribe").path("get")
                .path("description").asText()).contains("actorCount");
    }

    private JsonNode resolve(JsonNode api, JsonNode schema) {
        return schema.has("$ref") ? api.at(schema.path("$ref").asText().substring(1)) : schema;
    }
}
