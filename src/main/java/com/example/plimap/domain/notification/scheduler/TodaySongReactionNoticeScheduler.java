package com.example.plimap.domain.notification.scheduler;

import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import com.example.plimap.domain.notification.repository.TodaySongReactionNoticeRepository;
import com.example.plimap.domain.notification.service.command.TodaySongReactionNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TodaySongReactionNoticeScheduler {
    private final TodaySongReactionNoticeRepository notices;
    private final NotificationTimeRepository time;
    private final TodaySongReactionNotificationService service;

    @Scheduled(fixedDelayString = "${plimap.notification.today-song-reaction.poll-interval:30s}")
    public void dispatch() {
        notices.findDue(time.currentTime()).forEach(service::dispatch);
    }
}
