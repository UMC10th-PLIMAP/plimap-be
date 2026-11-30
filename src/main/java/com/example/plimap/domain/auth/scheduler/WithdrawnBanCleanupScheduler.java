package com.example.plimap.domain.auth.scheduler;

import com.example.plimap.domain.auth.service.command.WithdrawnBanCommandService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 만료된 재가입 제한 기록을 매일 지운다(정책 2-3). 로그인 확인은 만료 시각으로 걸러지므로 정리가 늦어도 동작에는 영향이 없다.
// 여러 인스턴스에서 동시에 실행돼도 같은 조건의 DELETE라 안전하다.
@Slf4j
@Component
@RequiredArgsConstructor
public class WithdrawnBanCleanupScheduler {

    private final WithdrawnBanCommandService withdrawnBanCommandService;

    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    public void deleteExpired() {
        int deleted = withdrawnBanCommandService.deleteExpired();
        log.info("만료된 재가입 제한 기록 정리: {}건", deleted);
    }
}
