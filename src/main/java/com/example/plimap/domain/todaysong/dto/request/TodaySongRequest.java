package com.example.plimap.domain.todaysong.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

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
            @NotBlank(message = "기분 이모지를 선택해 주세요.")
            @Schema(example = "happy")
            String emojiId
    ) {}
}
