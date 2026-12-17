package com.example.plimap.global.external.instagram.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

// Graph API GET /{ig-user-id}/media 응답. timestamp는 "2026-12-17T10:00:00+0000" 형식이다.
public record InstagramMediaResponse(List<Media> data, Paging paging) {

    public InstagramMediaResponse {
        data = data == null ? List.of() : List.copyOf(data);
    }

    public record Media(
            String id,
            String caption,
            @JsonProperty("media_type") String mediaType,
            @JsonProperty("media_url") String mediaUrl,
            @JsonProperty("thumbnail_url") String thumbnailUrl,
            String permalink,
            String timestamp,
            Children children
    ) {
    }

    public record Children(List<Child> data) {

        public Children {
            data = data == null ? List.of() : List.copyOf(data);
        }
    }

    public record Child(
            @JsonProperty("media_type") String mediaType,
            @JsonProperty("media_url") String mediaUrl,
            @JsonProperty("thumbnail_url") String thumbnailUrl
    ) {
    }

    public record Paging(String next) {
    }
}
