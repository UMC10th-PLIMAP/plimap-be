package com.example.plimap.domain.home.service.command;

import com.example.plimap.domain.home.dto.MagazineOverview;

public interface MagazineCommandService {

    // 인스타그램 게시물을 다시 읽어 매거진에 반영한다. 실패해도 기존 게시물은 그대로 두고 결과만 기록한다.
    // 반환값은 이번 실행의 시각과 결과다.
    MagazineOverview.Sync sync();

    // 노출 여부를 바꾼다. 이미 같은 값이면 false
    boolean updateVisible(Long postId, boolean visible);

    // 홈 조회로 처음 나가는 오늘의 STORY를 확정한다. 이미 확정했으면 아무것도 하지 않는다.
    void confirmTodayStory();
}
