package com.example.plimap.domain.home.scheduler;

import com.example.plimap.domain.home.service.command.MagazineCommandService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 인스타 CDN 이미지 주소가 만료되기 전에 주기적으로 게시물을 다시 읽는다.
// ponytail: Cloud Run 요청 기반 과금이라 트래픽이 없으면 늦게 돈다. 정확한 주기가 필요하면 Cloud Scheduler로 옮긴다.
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "instagram.sync", name = "enabled", havingValue = "true")
public class MagazineSyncScheduler {

    private final MagazineCommandService magazineCommandService;

    @Scheduled(initialDelay = 60_000, fixedDelay = 3_600_000)
    public void run() {
        magazineCommandService.sync();
    }
}
