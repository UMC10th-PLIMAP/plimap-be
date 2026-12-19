package com.example.plimap.domain.notification.converter;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.notification.dto.Pagination;
import com.example.plimap.domain.notification.dto.response.NotificationResponse;
import com.example.plimap.domain.notification.entity.Notification;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.pin.entity.Pin;
import java.util.List;

public class NotificationConverter {

    private NotificationConverter() {}

    public static NotificationResponse.Item toItem(
            Notification notification,
            String actorProfileImageUrl,
            boolean isFollowing,
            boolean isFollowingViewer
    ) {
        Pin pin = notification.getPin();
        Member actor = notification.getActor();
        return new NotificationResponse.Item(
                notification.getId(),
                notification.getType(),
                actor == null ? null : actor.getId(),
                actor == null ? null : actor.getNickname(),
                actor == null ? null : actorProfileImageUrl,
                actor != null && isFollowing,
                actor != null && isFollowingViewer,
                pin != null ? pin.getId() : null,
                pin != null ? pin.getPlace().getName() : null,
                pin != null ? pin.getPlaceTrack().getTrack().getAlbumImageUrl() : null,
                notification.isRead(),
                notification.getCreatedAt(),
                notification.getType() == NotificationType.PIN_LIKED
                        ? Math.max(1, notification.getActorCount()) : null,
                notification.getSaveCount()
        );
    }

    public static <T> Pagination<T> toPagination(
            List<T> data,
            String nextCursor,
            Boolean hasNext,
            Integer pageSize
    ) {
        return Pagination.<T>builder()
                .data(data)
                .nextCursor(nextCursor)
                .hasNext(hasNext)
                .pageSize(pageSize)
                .build();
    }
}
