package com.example.plimap.domain.notification.repository;

import com.example.plimap.domain.notification.entity.QNotification;
import com.example.plimap.domain.notification.repository.query.NotificationVisibility;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationReadRepository {
    private final JPAQueryFactory queryFactory;

    public boolean markRead(Long memberId, Long notificationId, Instant now, Instant cutoff) {
        QNotification notification = QNotification.notification;
        return queryFactory.update(notification)
                .set(notification.readAt, notification.readAt.coalesce(now))
                .where(notification.id.eq(notificationId), NotificationVisibility.visibleTo(memberId, cutoff))
                .execute() == 1;
    }

    public void markAllRead(Long memberId, Instant now, Instant cutoff) {
        QNotification notification = QNotification.notification;
        queryFactory.update(notification).set(notification.readAt, now)
                .where(NotificationVisibility.visibleTo(memberId, cutoff), notification.readAt.isNull(),
                        notification.createdAt.loe(now))
                .execute();
    }
}
