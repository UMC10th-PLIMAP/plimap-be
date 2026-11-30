package com.example.plimap.domain.home.service.query;

import com.example.plimap.domain.home.dto.response.HomeResponse;

public interface WeeklyTrackRankingQueryService {
    HomeResponse.WeeklyTopTracks getWeeklyTopTracks();
}
