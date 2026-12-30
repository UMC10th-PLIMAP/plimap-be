package com.example.plimap.domain.todaysong.dto.request;

import com.example.plimap.domain.todaysong.enums.MoodSelectionSource;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.hibernate.validator.constraints.CodePointLength;
import tools.jackson.databind.JsonNode;

public final class TodaySongRequest {

    private TodaySongRequest() {
    }

    public record Reaction(
            @NotBlank(message = "반응 이모지를 선택해 주세요.")
            @Schema(example = "heart", allowableValues = {
                    "hot_face", "hundred", "fire", "heart", "thumbs_up", "partying_face", "slightly_smiling_face"
            })
            String emojiId
    ) {}

    public record Create(
            @NotNull(message = "iTunes 곡 ID를 입력해 주세요.")
            @Positive(message = "iTunes 곡 ID는 양수여야 합니다.")
            Long itunesTrackId,
            @NotNull(message = "재생 시작 위치를 입력해 주세요.")
            @PositiveOrZero(message = "재생 시작 위치는 0밀리초 이상이어야 합니다.")
            @Schema(description = "30초 재생 구간의 시작 위치(밀리초)", example = "15000")
            Integer clipStartMs,
            @Schema(description = "기분 선택 경로. 최근 검색어로 검색한 경우도 SEARCH", example = "SEARCH")
            MoodSelectionSource selectedVia,
            @Schema(description = "SEARCH 선택 시 마지막 검색어. 앞뒤 공백을 제외하고 1~20자", example = "설렌다",
                    maxLength = 20)
            @CodePointLength(max = 20, message = "기분 검색어는 최대 20자까지 입력해 주세요.")
            @Pattern(regexp = "[^\\x00]*", message = "기분 검색어에 허용되지 않는 문자가 포함되어 있습니다.")
            String searchKeyword,
            @NotBlank(message = "기분 이모지를 선택해 주세요.")
            @Schema(example = "happy")
            String emojiId
    ) {
        public Create {
            if (searchKeyword != null) {
                searchKeyword = searchKeyword.strip();
            }
        }

        public Create(Long itunesTrackId, Integer clipStartMs, String emojiId) {
            this(itunesTrackId, clipStartMs, null, null, emojiId);
        }

        @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
        public static Create from(
                @JsonProperty("itunesTrackId") Long itunesTrackId,
                @JsonProperty("clipStartMs") Integer clipStartMs,
                @JsonProperty("emojiId") String emojiId,
                @JsonProperty("selectedVia") JsonNode selectedVia,
                @JsonProperty("searchKeyword") JsonNode searchKeyword
        ) {
            String source = readOptionalText(selectedVia);
            return new Create(
                    itunesTrackId, clipStartMs,
                    source == null ? null : MoodSelectionSource.valueOf(source),
                    readOptionalText(searchKeyword), emojiId
            );
        }

        @JsonIgnore
        @Schema(hidden = true)
        @AssertTrue(message = "검색으로 기분을 골랐을 때만 검색어를 입력해 주세요.")
        public boolean isMoodSelectionValid() {
            if (selectedVia == MoodSelectionSource.SEARCH) {
                return searchKeyword != null && !searchKeyword.isEmpty();
            }
            return searchKeyword == null;
        }

        private static String readOptionalText(JsonNode node) {
            if (node == null || node.isNull()) {
                return null;
            }
            if (!node.isTextual()) {
                throw new IllegalArgumentException("기분 선택 경로와 검색어는 문자열이어야 합니다.");
            }
            return node.stringValue();
        }
    }
}
