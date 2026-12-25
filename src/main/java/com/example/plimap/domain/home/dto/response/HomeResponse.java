package com.example.plimap.domain.home.dto.response;

import com.example.plimap.domain.place.dto.PlaceAdministrativeRegion;
import io.swagger.v3.oas.annotations.media.Schema;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingItem;
import com.example.plimap.domain.home.enums.MagazineSlot;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class HomeResponse {

    @Schema(name = "HomeWeeklyTopTracksResponse")
    public record WeeklyTopTracks(
            @Schema(description = "가장 최근 성공한 집계의 기준일. 스냅샷이 없으면 null", example = "2026-11-28", nullable = true)
            LocalDate baseDate,
            @Schema(description = "순위 오름차순 곡 목록. 스냅샷이 없거나 집계가 0건이면 빈 배열")
            List<WeeklyTopTrack> tracks
    ) {
        public WeeklyTopTracks { tracks = List.copyOf(tracks); }
    }

    @Schema(name = "HomeWeeklyTopTrackResponse")
    public record WeeklyTopTrack(
            @Schema(description = "순위 (1~9)") Integer rank,
            @Schema(description = "YouTube 영상 ID") String youtubeVideoId,
            @Schema(description = "재생 시작 시각 (밀리초)") Integer clipStartMs,
            @Schema(description = "곡 제목") String title,
            @Schema(description = "가수") String artist,
            @Schema(description = "앨범 이미지 URL", nullable = true) String albumImageUrl,
            @Schema(description = "최근 7일 활성 핀 수") Long pinCount,
            @Schema(description = "대표 읍/면/동", nullable = true) String representativeRegion,
            @Schema(description = "대표 지역 외 고유 장소 수") Long otherPlaceCount
    ) {
        public static WeeklyTopTrack from(WeeklyTrackRankingItem item) {
            var track = item.getTrack();
            return new WeeklyTopTrack((int) item.getRank(), track.getProviderTrackId(),
                    item.getClipStartMs(), track.getTitle(), track.getArtistName(),
                    track.getAlbumImageUrl(), item.getPinCount(), item.getRepresentativeRegion(),
                    item.getOtherPlaceCount());
        }
    }

    @Schema(name = "HomeMagazineResponse")
    public record Magazine(
            @Schema(description = "슬롯 순서(NEW, POPULAR, PICK, STORY)대로 최대 4개. 게시물이 없는 슬롯은 빠집니다. 비어 있으면 매거진 섹션을 숨깁니다.")
            List<MagazinePost> posts
    ) {
        public Magazine { posts = List.copyOf(posts); }
    }

    @Schema(name = "HomeMagazinePostResponse")
    public record MagazinePost(
            @Schema(description = "매거진 게시물 ID. PICK이면 다음 조회의 excludeCurationId로 보냅니다.", example = "12") Long curationId,
            @Schema(description = "슬롯", example = "NEW") MagazineSlot slot,
            @Schema(description = "카드 타이틀. 캡션의 첫 문구이며 맨 앞 이모지는 뺍니다.") String title,
            @Schema(description = "썸네일 이미지 URL(자체 스토리지). 아직 옮기지 못한 기존 게시물은 만료되는 인스타 CDN 주소", nullable = true) String thumbnailUrl,
            @Schema(description = "슬라이드 이미지 URL. 캐러셀이면 전체, 아니면 대표 이미지 하나(영상 제외). 아직 자체 스토리지로 옮기지 못한 게시물은 만료되는 인스타 CDN 주소") List<String> imageUrls,
            @Schema(description = "인스타그램 게시물 링크") String permalink,
            @Schema(description = "인스타그램 게시 시각") Instant postedAt
    ) {
        public static MagazinePost of(com.example.plimap.domain.home.entity.MagazinePost post, MagazineSlot slot,
                                      String thumbnailUrl, List<String> imageUrls) {
            return new MagazinePost(post.getId(), slot, post.getTitle(), thumbnailUrl,
                    List.copyOf(imageUrls), post.getPermalink(), post.getPostedAt());
        }
    }

    private HomeResponse() {
    }

    @Schema(name = "HomeContextResponse")
    public record Context(
            @Schema(description = "로그인 사용자 닉네임", example = "델리만쥬", nullable = true)
            String nickname,
            @Schema(
                    description = "현재 위치 행정구역. 행정동 결과가 없어도 객체는 항상 존재합니다.",
                    requiredMode = Schema.RequiredMode.REQUIRED
            )
            CurrentRegion currentRegion
    ) {
    }

    @Schema(name = "HomeCurrentRegionResponse")
    public record CurrentRegion(
            @Schema(description = "시/도", example = "서울특별시", nullable = true)
            String sido,
            @Schema(description = "시/군/구", example = "강남구", nullable = true)
            String sigungu,
            @Schema(description = "읍/면/동", example = "역삼1동", nullable = true)
            String eupMyeonDong,
            @Schema(
                    description = "시/도와 시/군/구를 공백으로 연결한 표시명",
                    example = "서울특별시 강남구",
                    nullable = true
            )
            String displayName
    ) {

        public static CurrentRegion from(PlaceAdministrativeRegion region) {
            String displayName = region.sido() == null || region.sigungu() == null
                    ? null
                    : region.sido() + " " + region.sigungu();
            return new CurrentRegion(
                    region.sido(),
                    region.sigungu(),
                    region.eupMyeonDong(),
                    displayName
            );
        }
    }
}
