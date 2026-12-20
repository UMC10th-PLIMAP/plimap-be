package com.example.plimap.domain.home.service.command;

import com.example.plimap.domain.home.dto.WeeklyRankingPolicy;
import com.example.plimap.domain.home.dto.WeeklyRankingResult;
import java.time.LocalDate;

public interface WeeklyTrackRankingCommandService {

    WeeklyRankingResult aggregateAndSave(
            LocalDate baseDate, WeeklyRankingPolicy policy);

    int aggregateAndSave(LocalDate baseDate);

    // 랭킹 제외(ADM-06). 새로 제외했으면 true, 이미 제외된 곡이면 아무것도 바꾸지 않고 false.
    boolean excludeTrack(Long trackId, Long adminId, String reason);

    // 랭킹 제외 해제. 제외돼 있던 곡이면 true.
    boolean includeTrack(Long trackId);
}
