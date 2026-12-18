package com.example.plimap.domain.notification.service.command;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.notification.enums.NotificationType;
import java.util.List;
import java.util.UUID;

public interface NotificationCommandService {

    void createFollowNotification(Long recipientId, Long actorId, UUID eventId);

    void createPinCreatedNotifications(Long pinId, Long authorId);

    void createPinLikedNotification(Long recipientId, Long actorId, Long pinId, UUID eventId);

    void createSaveNotification(Long recipientId, Long actorId, Long pinId, int step, UUID eventId);

    void withdrawFirstSave(Long recipientId, Long actorId, Long pinId);

    boolean hasFirstSaveToWithdraw(Long placeId, Long actorId);

    void createServiceNotification(Member recipient, NotificationType type);

    void deleteByMemberId(Long memberId);

    void deleteByPinIds(List<Long> pinIds);
}
