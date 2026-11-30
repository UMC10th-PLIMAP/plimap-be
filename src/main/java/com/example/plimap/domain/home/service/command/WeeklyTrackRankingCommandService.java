package com.example.plimap.domain.home.service.command;

import java.time.LocalDate;

public interface WeeklyTrackRankingCommandService {

    int aggregateAndSave(LocalDate baseDate);
}
