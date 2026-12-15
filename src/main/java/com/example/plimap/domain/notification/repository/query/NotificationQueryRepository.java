package com.example.plimap.domain.notification.repository.query;

import com.example.plimap.domain.notification.dto.Pagination;
import com.example.plimap.domain.notification.enums.NotificationCategory;

public interface NotificationQueryRepository {

    default Pagination<NotificationRow> findNotifications(Long memberId, String cursor, Integer pageSize) {
        return findNotifications(memberId, cursor, pageSize, NotificationCategory.ALL);
    }

    Pagination<NotificationRow> findNotifications(Long memberId, String cursor, Integer pageSize, NotificationCategory category);

    long countUnread(Long memberId);
}
