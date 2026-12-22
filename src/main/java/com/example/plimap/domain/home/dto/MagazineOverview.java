package com.example.plimap.domain.home.dto;

import com.example.plimap.domain.home.entity.MagazinePost;
import com.example.plimap.domain.home.entity.MagazineSyncState;
import com.example.plimap.domain.home.enums.MagazineSlot;
import com.example.plimap.domain.home.enums.MagazineSyncStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

// 관리자 홈 운영(ADM-06)의 매거진 게시물과 마지막 동기화 결과
@Schema(name = "AdminMagazineResponse")
public record MagazineOverview(
        @Schema(description = "게시물 목록(게시일 최신순)")
        List<Post> posts,
        @Schema(description = "마지막 동기화 결과")
        Sync sync
) {

    public MagazineOverview {
        posts = List.copyOf(posts);
    }

    @Schema(name = "AdminMagazinePostResponse")
    public record Post(
            @Schema(description = "매거진 게시물 ID") Long id,
            @Schema(description = "썸네일 이미지 URL(자체 스토리지). 아직 옮기지 못한 기존 게시물은 인스타 CDN 주소", nullable = true) String thumbnailUrl,
            @Schema(description = "홈 카드 타이틀. 캡션에서 빈 줄, 구분선, 이모지만 있는 줄을 건너뛴 첫 문구(맨 앞 이모지 제거). 문구가 없으면 null", nullable = true) String title,
            @Schema(description = "인스타그램 게시 시각") Instant postedAt,
            @Schema(description = "현재 홈 고정 슬롯(NEW, POPULAR, STORY). 배정되지 않았으면 null. PICK은 조회마다 랜덤이라 표시하지 않음", nullable = true) MagazineSlot slot,
            @Schema(description = "홈 노출 여부") boolean visible,
            @Schema(description = "title을 추출했는지(title != null). false면 홈에서 제외되고 경고 배지") boolean captionValid,
            @Schema(description = "인스타그램 게시물 링크") String permalink
    ) {

        public static Post of(MagazinePost post, MagazineSlot slot, String thumbnailUrl) {
            return new Post(post.getId(), thumbnailUrl, post.getTitle(), post.getPostedAt(), slot,
                    post.isVisible(), post.getTitle() != null, post.getPermalink());
        }
    }

    @Schema(name = "AdminMagazineSyncResponse")
    public record Sync(
            @Schema(description = "마지막 동기화 시도 시각. 아직 한 번도 안 했으면 null", nullable = true) Instant lastSyncedAt,
            @Schema(description = "마지막 동기화 결과. 아직 한 번도 안 했으면 null", nullable = true) MagazineSyncStatus status
    ) {

        public static Sync from(MagazineSyncState state) {
            return new Sync(state.getLastSyncedAt(), state.getLastStatus());
        }
    }
}
