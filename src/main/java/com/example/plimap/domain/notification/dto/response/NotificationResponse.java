package com.example.plimap.domain.notification.dto.response;

import com.example.plimap.domain.notification.enums.NotificationType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public class NotificationResponse {

    public record ReadAll(@Schema(description = "전체 읽음 처리 기준 시각 (UTC ISO 8601)") Instant readThrough) {}

    public record UnreadCount(@Schema(description = "가시 알림의 실제 미읽음 수. 99를 초과해도 실제 값 반환", example = "12") long unreadCount) {}

    @Schema(name = "NotificationItem")
    public record Item(
            Long notificationId,

            @Schema(example = "PIN_LIKED")
            NotificationType type,

            @Schema(description = "표시 행위자 ID. 행위자가 없는 알림은 null", nullable = true)
            Long actorId,

            @Schema(description = "표시 행위자의 최신 닉네임. 행위자가 없는 알림은 null", nullable = true)
            String actorNickname,

            String actorProfileImageUrl,

            @Schema(description = "FOLLOW 유형에서 내가 actor를 팔로우 중인지")
            boolean isFollowing,

            @Schema(description = "FOLLOW 유형에서 actor가 나를 팔로우 중인지")
            boolean isFollowingViewer,

            @Schema(description = "관련 PIN ID. 관련 PIN이 없으면 null", nullable = true)
            Long pinId,

            @Schema(description = "관련 PIN의 장소명. 관련 PIN이 없으면 null", nullable = true)
            String placeName,

            @Schema(description = "관련 PIN 또는 오늘의 곡의 앨범 이미지. 이미지가 없거나 해당 알림 유형에서 사용하지 않으면 null", nullable = true)
            String albumImageUrl,

            @Schema(description = "오늘의 곡 반응 알림의 대상 곡 ID", nullable = true)
            Long todaySongId,

            @Schema(description = "반응자가 한 명인 오늘의 곡 알림의 이모지 ID", example = "heart", nullable = true)
            String reactionEmojiId,

            @Schema(example = "false")
            boolean read,

            Instant createdAt,

            @Schema(description = "핀 좋아요 또는 오늘의 곡 반응의 표시 행위자 수. 단일 반응은 1이며 그 외 유형은 null",
                    example = "3", nullable = true)
            Integer actorCount,

            @Schema(description = "저장 마일스톤 도달 인원(5, 10, 50, 100). 다른 유형은 null",
                    example = "5", nullable = true)
            Integer saveCount
    ) {}
}
