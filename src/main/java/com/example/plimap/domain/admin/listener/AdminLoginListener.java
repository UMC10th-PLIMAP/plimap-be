package com.example.plimap.domain.admin.listener;

import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.auth.event.AdminLoggedInEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AdminLoginListener {

    private final AdminCommandService adminCommandService;

    // 로그인과 같은 흐름에서 동기로 기록한다. 요청 IP를 함께 남기려면 요청 스레드에서 실행해야 한다.
    @EventListener
    public void recordLogin(AdminLoggedInEvent event) {
        adminCommandService.recordAdminLogin(event.memberId());
    }
}
