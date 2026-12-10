package com.example.plimap.domain.notification.scheduler;

import com.example.plimap.domain.notification.repository.FcmSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FcmSessionCleanupScheduler {

    private final FcmSessionRepository sessions;

    @Scheduled(fixedDelay = 60000)
    public void deleteExpiredSessions() {
        sessions.deleteExpired();
    }
}
