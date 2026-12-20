package com.example.plimap.domain.home.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

public record WeeklyTrackRankingPeriod(Instant startInclusive, Instant endExclusive) {

    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    public static LocalDate baseDateAt(Instant executionTime) {
        return executionTime.atZone(ZONE).toLocalDate().minusDays(1);
    }

    public static WeeklyTrackRankingPeriod from(LocalDate baseDate) {
        Objects.requireNonNull(baseDate, "baseDate must not be null");
        return new WeeklyTrackRankingPeriod(
                baseDate.minusDays(6).atStartOfDay(ZONE).toInstant(),
                baseDate.plusDays(1).atStartOfDay(ZONE).toInstant());
    }
}
