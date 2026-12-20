package com.example.plimap.domain.home.entity;

import com.example.plimap.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "weekly_track_ranking_snapshot", uniqueConstraints = @UniqueConstraint(
        name = "uk_weekly_track_ranking_snapshot_base_date", columnNames = "base_date"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WeeklyTrackRankingSnapshot extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "base_date", nullable = false)
    private LocalDate baseDate;

    @Builder
    private WeeklyTrackRankingSnapshot(LocalDate baseDate) {
        this.baseDate = baseDate;
    }

    public static WeeklyTrackRankingSnapshot create(LocalDate baseDate) {
        return WeeklyTrackRankingSnapshot.builder().baseDate(baseDate).build();
    }
}
