package com.example.plimap.domain.home.dto;

import com.example.plimap.domain.home.entity.MagazinePost;
import com.example.plimap.domain.home.service.MagazineCaptionParser;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

// 매거진 게시물 상세(HM-05-01). 본문과 해시태그는 저장된 캡션에서 조회할 때 뽑는다.
@Schema(name = "MagazineDetailResponse")
public record MagazineDetail(
        @Schema(description = "매거진 게시물 ID", example = "12") Long id,
        @Schema(description = "인스타그램 게시 시각") Instant postedAt,
        @Schema(description = "타이틀. 캡션에 문구가 없으면 null(관리자 조회에서만 가능)", nullable = true) String title,
        @Schema(description = "본문. 줄바꿈과 이모지를 그대로 두고 맨 위 '-' 줄, 타이틀 줄, 해시태그를 뺍니다. 없으면 빈 문자열") String body,
        @Schema(description = "카드뉴스 사진 전체(올린 순서, 영상 제외). 사진이 1장이면 1개. 아직 자체 스토리지로 옮기지 못한 게시물은 만료되는 인스타 CDN 주소") List<String> imageUrls,
        @Schema(description = "해시태그('#' 제외, 적힌 순서, 중복 제외)") List<String> hashtags,
        @Schema(description = "인스타그램 게시물 링크") String permalink
) {

    public MagazineDetail {
        imageUrls = List.copyOf(imageUrls);
        hashtags = List.copyOf(hashtags);
    }

    public static MagazineDetail of(MagazinePost post, List<String> imageUrls) {
        return new MagazineDetail(post.getId(), post.getPostedAt(), post.getTitle(),
                MagazineCaptionParser.body(post.getCaption()), imageUrls,
                MagazineCaptionParser.hashtags(post.getCaption()), post.getPermalink());
    }
}
