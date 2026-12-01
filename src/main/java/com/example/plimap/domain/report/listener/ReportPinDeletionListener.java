package com.example.plimap.domain.report.listener;

import com.example.plimap.domain.pin.event.PinsDeletedEvent;
import com.example.plimap.domain.report.service.command.ReportCommandService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// 핀이 삭제되면(직접·벌점·탈퇴) 그 핀에 대한 신고 기록도 지운다(정책 1-5). 대상이 없어져 다시 신고될 일이 없다.
// 핀 삭제와 같은 트랜잭션에서 동기로 실행해야 하드 삭제 시 report.reported_pin_id(RESTRICT)에 걸리지 않는다.
@Component
@RequiredArgsConstructor
public class ReportPinDeletionListener {

    private final ReportCommandService reportCommandService;

    @EventListener
    public void handle(PinsDeletedEvent event) {
        reportCommandService.deleteReportsByPinIds(event.pinIds());
    }
}
