package com.example.plimap.domain.notification.listener;

import com.example.plimap.domain.member.event.MemberSuspensionLiftedEvent;
import com.example.plimap.domain.member.event.MemberSuspensionStartedEvent;
import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.notification.repository.SuspensionNotificationRepository;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushOutboxService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class SuspensionNotificationListener {
    private final SuspensionNotificationRepository episodes;
    private final NotificationPushOutboxService outbox;
    private final NotificationCommandService notifications;

    @Value("${plimap.notification.suspension-push-enabled:false}")
    private boolean pushEnabled;

    @Value("${plimap.notification.suspension-lift-enabled:false}")
    private boolean liftEnabled;

    @EventListener
    public void onStarted(MemberSuspensionStartedEvent event) {
        UUID episodeId = event.episodeId();
        if (event.replacesExpiredEpisode()) {
            // 회차 종료와 회원의 ACTIVE 전이는 별개의 처리다.
            episodes.finishBeforeReplacement(event.memberId(), episodeId);
        }
        if (!pushEnabled && !liftEnabled) {
            return;
        }
        if (episodes.start(event.memberId(), episodeId, liftEnabled) && pushEnabled) {
            outbox.enqueue("SUSPENSION:" + episodeId, episodeId, NotificationChannelPolicy.SUSPENSION,
                    event.memberId(), null, null);
        }
    }

    @EventListener
    public void onLifted(MemberSuspensionLiftedEvent event) {
        if (episodes.finish(event.member().getId()) && liftEnabled) {
            notifications.createServiceNotification(event.member(), NotificationType.SUSPENSION_LIFTED);
        }
    }
}
