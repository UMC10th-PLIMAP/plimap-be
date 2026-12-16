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

            Long actorId,

            @Schema(description = "알림을 발생시킨 회원의 닉네임")
            String actorNickname,

            String actorProfileImageUrl,

            @Schema(description = "FOLLOW 유형에서 내가 actor를 팔로우 중인지")
            boolean isFollowing,

            @Schema(description = "FOLLOW 유형에서 actor가 나를 팔로우 중인지")
            boolean isFollowingViewer,

            @Schema(description = "PIN_CREATED, PIN_LIKED 유형일 때만 존재")
            Long pinId,

            @Schema(description = "PIN_CREATED, PIN_LIKED 유형일 때만 존재")
            String placeName,

            @Schema(description = "PIN_CREATED, PIN_LIKED 유형일 때만 존재")
            String albumImageUrl,

            @Schema(example = "false")
            boolean read,

            Instant createdAt,

            @Schema(description = "좋아요 알림의 표시 행위자 수. 기존 단일 좋아요는 1, 좋아요 이외의 유형은 null",
                    example = "3", nullable = true)
            Integer actorCount
    ) {}
}
