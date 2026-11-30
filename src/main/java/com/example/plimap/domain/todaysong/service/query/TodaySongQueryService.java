package com.example.plimap.domain.todaysong.service.query;

import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;

public interface TodaySongQueryService {

    TodaySongResponse.Detail getTodaySong(Long todaySongId);
}
