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

            @Schema(description = "관련 PIN의 앨범 이미지. 이미지나 관련 PIN이 없으면 null", nullable = true)
            String albumImageUrl,

            @Schema(example = "false")
            boolean read,

            Instant createdAt,

            @Schema(description = "좋아요 알림의 표시 행위자 수. 기존 단일 좋아요는 1, 좋아요 이외의 유형은 null",
                    example = "3", nullable = true)
            Integer actorCount,

            @Schema(description = "저장 마일스톤 도달 인원(5, 10, 50, 100). 다른 유형은 null",
                    example = "5", nullable = true)
            Integer saveCount
    ) {}
}
