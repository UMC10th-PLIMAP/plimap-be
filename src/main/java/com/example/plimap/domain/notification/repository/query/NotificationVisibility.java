package com.example.plimap.domain.notification.repository.query;

import com.example.plimap.domain.notification.entity.QNotification;
import com.example.plimap.domain.pin.entity.QPin;
import com.example.plimap.global.visibility.Visibility;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.JPAExpressions;
import java.time.Instant;

public final class NotificationVisibility {
    private NotificationVisibility() {}

    public static BooleanExpression visibleTo(Long memberId, Instant cutoff) {
        QNotification notification = QNotification.notification;
        QPin target = new QPin("visibleNotificationPin");
        return notification.recipient.id.eq(memberId)
                .and(notification.withdrawnAt.isNull())
                .and(notification.createdAt.gt(cutoff))
                .and(notification.actor.isNull().or(Visibility.notBlocked(notification.actor.id, memberId)))
                .and(notification.pin.isNull().or(JPAExpressions.selectOne().from(target)
                        .where(target.id.eq(notification.pin.id), target.deletedAt.isNull(),
                                target.reportCount.lt(Visibility.REPORT_HIDE_THRESHOLD)).exists()));
    }
}
