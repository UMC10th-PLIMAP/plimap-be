package com.example.plimap.global.batch;

import com.example.plimap.domain.home.dto.WeeklyRankingPolicy;
import com.example.plimap.domain.home.dto.WeeklyTrackRankingPeriod;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Set;

public record WeeklyRankingOptions(LocalDate baseDate, WeeklyRankingPolicy policy) {
    public static WeeklyRankingOptions parse(String[] args, Clock clock) {
        var values = new HashMap<String, String>();
        for (String arg : args) {
            var parts = arg.split("=", 2);
            if (parts.length != 2 || !Set.of("--ranking.base-date", "--ranking.rebuild").contains(parts[0])
                    || values.putIfAbsent(parts[0], parts[1]) != null) {
                throw new IllegalArgumentException("Unsupported or duplicate batch argument");
            }
        }
        String rebuild = values.getOrDefault("--ranking.rebuild", "false");
        if (!Set.of("true", "false").contains(rebuild)) {
            throw new IllegalArgumentException("ranking.rebuild must be true or false");
        }
        boolean explicit = values.containsKey("--ranking.base-date");
        if (Boolean.parseBoolean(rebuild) && !explicit) {
            throw new IllegalArgumentException("REBUILD requires ranking.base-date");
        }
        var yesterday = WeeklyTrackRankingPeriod.baseDateAt(clock.instant());
        LocalDate date;
        try {
            date = explicit ? LocalDate.parse(values.get("--ranking.base-date")) : yesterday;
        } catch (java.time.format.DateTimeParseException exception) {
            throw new IllegalArgumentException("Invalid base date format");
        }
        if (date.isAfter(yesterday)) {
            throw new IllegalArgumentException("Base date must be before today in Asia/Seoul");
        }
        return new WeeklyRankingOptions(date,
                Boolean.parseBoolean(rebuild) ? WeeklyRankingPolicy.REBUILD : WeeklyRankingPolicy.IF_ABSENT);
    }
}
