package com.example.plimap.domain.home.service.query;

import com.example.plimap.domain.home.dto.WeeklyRankingOverview;
import com.example.plimap.domain.home.dto.response.HomeResponse;

public interface WeeklyTrackRankingQueryService {
    HomeResponse.WeeklyTopTracks getWeeklyTopTracks();

    // 관리자 홈 운영(ADM-06): 현재 스냅샷과 제외 곡
    WeeklyRankingOverview getRankingOverview();
}
