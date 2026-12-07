package com.example.plimap.domain.home.dto;

import com.example.plimap.domain.home.entity.RankingExcludedTrack;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingItem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

// 관리자 홈 운영(ADM-06)의 주간 랭킹 현황
@Schema(name = "AdminWeeklyRankingResponse")
public record WeeklyRankingOverview(
        @Schema(description = "현재 스냅샷 기준일. 스냅샷이 없으면 null", example = "2026-12-07", nullable = true)
        LocalDate baseDate,
        @Schema(description = "현재 스냅샷을 마지막으로 집계한 시각. 스냅샷이 없으면 null", nullable = true)
        Instant aggregatedAt,
        @Schema(description = "순위 오름차순 곡 목록")
        List<RankedTrack> tracks,
        @Schema(description = "랭킹 제외 곡(최근 제외순)")
        List<ExcludedTrack> excludedTracks
) {

    public WeeklyRankingOverview {
        tracks = List.copyOf(tracks);
        excludedTracks = List.copyOf(excludedTracks);
    }

    @Schema(name = "AdminWeeklyRankedTrackResponse")
    public record RankedTrack(
            @Schema(description = "순위 (1~9)") Integer rank,
            @Schema(description = "곡 ID. 랭킹 제외 API에 쓴다") Long trackId,
            @Schema(description = "곡 제목") String title,
            @Schema(description = "가수") String artist,
            @Schema(description = "앨범 이미지 URL", nullable = true) String albumImageUrl,
            @Schema(description = "최근 7일 활성 핀 수") Long pinCount,
            @Schema(description = "대표 읍/면/동", nullable = true) String representativeRegion,
            @Schema(description = "이미 제외한 곡인지. 제외는 다음 배치부터 반영돼 현재 스냅샷에 남아 있을 수 있다") boolean excluded
    ) {
        public static RankedTrack of(WeeklyTrackRankingItem item, boolean excluded) {
            var track = item.getTrack();
            return new RankedTrack((int) item.getRank(), track.getId(), track.getTitle(), track.getArtistName(),
                    track.getAlbumImageUrl(), item.getPinCount(), item.getRepresentativeRegion(), excluded);
        }
    }

    @Schema(name = "AdminRankingExcludedTrackResponse")
    public record ExcludedTrack(
            @Schema(description = "곡 ID") Long trackId,
            @Schema(description = "곡 제목") String title,
            @Schema(description = "가수") String artist,
            @Schema(description = "앨범 이미지 URL", nullable = true) String albumImageUrl,
            @Schema(description = "제외 사유", nullable = true) String reason,
            @Schema(description = "제외한 관리자 ID") Long adminId,
            @Schema(description = "제외 시각") Instant excludedAt
    ) {
        public static ExcludedTrack from(RankingExcludedTrack excluded) {
            var track = excluded.getTrack();
            return new ExcludedTrack(excluded.getTrackId(), track.getTitle(), track.getArtistName(),
                    track.getAlbumImageUrl(), excluded.getReason(), excluded.getAdminId(), excluded.getCreatedAt());
        }
    }
}
