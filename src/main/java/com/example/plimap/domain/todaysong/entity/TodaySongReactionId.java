package com.example.plimap.domain.todaysong.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
public record TodaySongReactionId(
        @Column(name = "today_song_id") Long todaySongId,
        @Column(name = "member_id") Long memberId
) implements Serializable {}
