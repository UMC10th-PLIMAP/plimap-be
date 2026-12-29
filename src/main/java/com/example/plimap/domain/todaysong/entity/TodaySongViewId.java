package com.example.plimap.domain.todaysong.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
public record TodaySongViewId(
        @Column(name = "today_song_id") Long todaySongId,
        @Column(name = "viewer_id") Long viewerId
) implements Serializable {}
