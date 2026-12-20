package com.example.plimap.domain.notification.listener;

import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.pin.event.PinsDeletedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// 핀이 삭제되면 그 핀을 가리키는 알림(PIN_CREATED·PIN_LIKED)도 지운다. 사라진 핀으로 가는 알림을 남기지 않는다.
// 핀 삭제와 같은 트랜잭션에서 동기로 실행해야 하드 삭제 시 notification.pin_id(RESTRICT)에 걸리지 않는다.
@Component
@RequiredArgsConstructor
public class NotificationPinDeletionListener {

    private final NotificationCommandService notificationCommandService;

    @EventListener
    public void handle(PinsDeletedEvent event) {
        notificationCommandService.deleteByPinIds(event.pinIds());
    }
}
