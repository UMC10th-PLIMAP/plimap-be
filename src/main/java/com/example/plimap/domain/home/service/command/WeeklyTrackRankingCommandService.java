package com.example.plimap.domain.home.service.command;

import com.example.plimap.domain.home.dto.WeeklyRankingPolicy;
import com.example.plimap.domain.home.dto.WeeklyRankingResult;
import java.time.LocalDate;

public interface WeeklyTrackRankingCommandService {

    WeeklyRankingResult aggregateAndSave(
            LocalDate baseDate, WeeklyRankingPolicy policy);

    int aggregateAndSave(LocalDate baseDate);
}
