package com.example.plimap.domain.notification.service.command.impl;

import com.example.plimap.domain.notification.exception.NotificationException;
import com.example.plimap.domain.notification.repository.NotificationReadRepository;
import com.example.plimap.domain.notification.service.NotificationRetentionPolicy;
import com.example.plimap.domain.notification.service.command.NotificationReadCommandService;
import com.example.plimap.global.apiPayload.code.GeneralErrorCode;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationReadCommandServiceImpl implements NotificationReadCommandService {
    private final NotificationReadRepository repository;
    private final Clock clock;

    @Override
    public void markRead(Long memberId, Long notificationId) {
        Instant now = clock.instant();
        if (!repository.markRead(memberId, notificationId, now, NotificationRetentionPolicy.cutoff(now))) {
            throw new NotificationException(GeneralErrorCode.NOT_FOUND);
        }
    }

    @Override
    public Instant markAllRead(Long memberId) {
        Instant now = clock.instant();
        repository.markAllRead(memberId, now, NotificationRetentionPolicy.cutoff(now));
        return now;
    }
}
