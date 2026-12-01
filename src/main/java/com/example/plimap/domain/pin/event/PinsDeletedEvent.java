package com.example.plimap.domain.pin.event;

import java.util.List;

// 핀이 삭제될 때(직접·벌점·탈퇴) 같은 트랜잭션 안에서 발행한다. 핀을 참조하는 신고·알림을 각 도메인이 정리한다.
// 하드 삭제 전에 발행해야 report/notification의 ON DELETE RESTRICT에 걸리지 않는다.
public record PinsDeletedEvent(List<Long> pinIds) {
}
