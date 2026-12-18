package com.example.plimap.domain.notification.service.query.impl;

import com.example.plimap.domain.notification.converter.NotificationConverter;
import com.example.plimap.domain.notification.dto.Pagination;
import com.example.plimap.domain.notification.dto.response.NotificationResponse;
import com.example.plimap.domain.notification.enums.NotificationCategory;
import com.example.plimap.domain.notification.repository.query.NotificationQueryRepository;
import com.example.plimap.domain.notification.repository.query.NotificationRow;
import com.example.plimap.domain.notification.service.query.NotificationQueryService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationQueryServiceImpl implements NotificationQueryService {

    private final NotificationQueryRepository notificationQueryRepository;
    private final ProfileImageStorage profileImageStorage;

    @Override
    public Pagination<NotificationResponse.Item> findNotifications(Long memberId, String cursor, Integer pageSize, NotificationCategory category) {
        Pagination<NotificationRow> notifications = notificationQueryRepository.findNotifications(memberId, cursor, pageSize, category);

        List<NotificationResponse.Item> data = notifications.data().stream()
                .map(row -> {
                    var actor = row.notification().getActor();
                    String imageUrl = actor == null ? null
                            : profileImageStorage.getPublicUrlOrNull(actor.getProfileImageObjectKey());
                    return NotificationConverter.toItem(row.notification(), imageUrl,
                            row.isFollowing(), row.isFollowingViewer());
                })
                .toList();

        return NotificationConverter.toPagination(
                data, notifications.nextCursor(), notifications.hasNext(), notifications.pageSize());
    }

    @Override
    public long countUnread(Long memberId) {
        return notificationQueryRepository.countUnread(memberId);
    }
}
