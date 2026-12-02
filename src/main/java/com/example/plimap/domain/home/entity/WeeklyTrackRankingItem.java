package com.example.plimap.domain.home.entity;

import com.example.plimap.domain.track.entity.Track;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "weekly_track_ranking_item", uniqueConstraints = {
        @UniqueConstraint(name = "uk_weekly_track_ranking_item_snapshot_rank",
                columnNames = {"snapshot_id", "rank"}),
        @UniqueConstraint(name = "uk_weekly_track_ranking_item_snapshot_track",
                columnNames = {"snapshot_id", "track_id"})
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WeeklyTrackRankingItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "snapshot_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_weekly_track_ranking_item_snapshot"))
    private WeeklyTrackRankingSnapshot snapshot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "track_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_weekly_track_ranking_item_track"))
    private Track track;

    @Column(name = "rank", nullable = false)
    private short rank;

    @Column(name = "pin_count", nullable = false)
    private long pinCount;

    @Column(name = "place_count", nullable = false)
    private long placeCount;

    @Column(name = "representative_region_code", length = 20)
    private String representativeRegionCode;

    @Column(name = "representative_region", length = 100)
    private String representativeRegion;

    @Column(name = "other_place_count", nullable = false)
    private long otherPlaceCount;

    @Column(name = "clip_start_ms", nullable = false)
    private int clipStartMs;

    @Builder
    private WeeklyTrackRankingItem(
            WeeklyTrackRankingSnapshot snapshot, Track track, short rank,
            long pinCount, long placeCount, String representativeRegionCode,
            String representativeRegion, long otherPlaceCount, int clipStartMs) {
        this.snapshot = snapshot;
        this.track = track;
        this.rank = rank;
        this.pinCount = pinCount;
        this.placeCount = placeCount;
        this.representativeRegionCode = representativeRegionCode;
        this.representativeRegion = representativeRegion;
        this.otherPlaceCount = otherPlaceCount;
        this.clipStartMs = clipStartMs;
    }

    public static WeeklyTrackRankingItem create(
            WeeklyTrackRankingSnapshot snapshot, Track track, short rank,
            long pinCount, long placeCount, String representativeRegionCode,
            String representativeRegion, long otherPlaceCount, int clipStartMs) {
        return WeeklyTrackRankingItem.builder()
                .snapshot(snapshot).track(track).rank(rank)
                .pinCount(pinCount).placeCount(placeCount)
                .representativeRegionCode(representativeRegionCode)
                .representativeRegion(representativeRegion)
                .otherPlaceCount(otherPlaceCount).clipStartMs(clipStartMs)
                .build();
    }
}
