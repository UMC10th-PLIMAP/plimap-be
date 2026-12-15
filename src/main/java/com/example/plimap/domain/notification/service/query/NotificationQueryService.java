package com.example.plimap.domain.notification.service.query;

import com.example.plimap.domain.notification.dto.Pagination;
import com.example.plimap.domain.notification.dto.response.NotificationResponse;
import com.example.plimap.domain.notification.enums.NotificationCategory;

public interface NotificationQueryService {

    default Pagination<NotificationResponse.Item> findNotifications(Long memberId, String cursor, Integer pageSize) {
        return findNotifications(memberId, cursor, pageSize, NotificationCategory.ALL);
    }

    Pagination<NotificationResponse.Item> findNotifications(Long memberId, String cursor, Integer pageSize, NotificationCategory category);

    long countUnread(Long memberId);
}
