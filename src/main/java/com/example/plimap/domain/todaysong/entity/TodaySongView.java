package com.example.plimap.domain.todaysong.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "today_song_view")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TodaySongView {

    @EmbeddedId
    private TodaySongViewId id;

    @Column(name = "viewed_at", nullable = false, updatable = false)
    private Instant viewedAt;
}
