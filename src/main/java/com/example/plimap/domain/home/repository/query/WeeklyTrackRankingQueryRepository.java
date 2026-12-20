package com.example.plimap.domain.home.repository.query;

import com.example.plimap.domain.home.dto.WeeklyTrackRankingAggregate;
import com.example.plimap.domain.home.dto.WeeklyTrackRankingPeriod;
import java.util.List;

public interface WeeklyTrackRankingQueryRepository {

    List<WeeklyTrackRankingAggregate> aggregate(WeeklyTrackRankingPeriod period);
}
