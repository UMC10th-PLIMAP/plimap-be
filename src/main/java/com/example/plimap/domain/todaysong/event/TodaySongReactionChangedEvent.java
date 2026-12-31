package com.example.plimap.domain.todaysong.event;

public record TodaySongReactionChangedEvent(Long todaySongId, Long ownerId, Long actorId, boolean newReactor) {}
