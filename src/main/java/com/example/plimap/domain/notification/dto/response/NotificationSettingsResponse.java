package com.example.plimap.domain.notification.dto.response;

import com.example.plimap.domain.notification.repository.NotificationSettingsRepository.Settings;
import io.swagger.v3.oas.annotations.media.Schema;

public record NotificationSettingsResponse(
        @Schema(description = "좋아요·저장 푸시 수신 여부", example = "true") boolean likeAndSaveEnabled,
        @Schema(description = "팔로우 푸시 수신 여부", example = "true") boolean followEnabled,
        @Schema(description = "오늘의 곡 반응 푸시 수신 여부", example = "true") boolean todaySongReactionEnabled) {
    public static NotificationSettingsResponse from(Settings settings) {
        return new NotificationSettingsResponse(
                settings.likeAndSaveEnabled(), settings.followEnabled(), settings.todaySongReactionEnabled());
    }
}
