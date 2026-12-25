package com.example.plimap.domain.home.entity;

import com.example.plimap.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// 홈 매거진(HM-05)에 쓰는 인스타그램 게시물. 동기화로만 만들고 고치며, 관리자는 노출 여부만 바꾼다.
// 동기화와 관리자 노출 변경이 겹쳐도 서로의 컬럼을 덮어쓰지 않도록 바뀐 컬럼만 UPDATE한다.
@Getter
@Entity
@DynamicUpdate
@Table(name = "magazine_post")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MagazinePost extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "instagram_id", nullable = false, updatable = false, length = 64)
    private String instagramId;

    @Column(name = "caption")
    private String caption;

    // 캡션에서 뽑은 첫 문구. 문구가 없으면 null이고, 홈에서 빠지며 관리자 화면에 캡션 경고가 뜬다.
    @Column(name = "title", length = 200)
    private String title;

    @Column(name = "media_type", nullable = false, length = 20)
    private String mediaType;

    @Column(name = "thumbnail_url")
    private String thumbnailUrl;

    // 자체 스토리지에 저장한 썸네일. null이면 아직 옮기지 못한 기존 게시물이라 thumbnailUrl(CDN)을 쓴다.
    @Column(name = "thumbnail_object_key", length = 500)
    private String thumbnailObjectKey;

    // 캐러셀이면 슬라이드 이미지 전체, 아니면 대표 이미지 하나
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "image_urls", nullable = false)
    private List<String> imageUrls;

    // 자체 스토리지에 저장한 캐러셀 사진(올린 순서). imageUrls와 장수가 다르면 아직 옮기지 못한 것이라 CDN 주소를 쓴다.
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "image_object_keys", nullable = false)
    private List<String> imageObjectKeys;

    @Column(name = "permalink", nullable = false)
    private String permalink;

    @Column(name = "posted_at", nullable = false)
    private Instant postedAt;

    @Column(name = "visible", nullable = false)
    private boolean visible;

    @Column(name = "like_count", nullable = false)
    private int likeCount;

    // STORY로 마지막에 재추천한 날짜(KST). 재추천한 적이 없으면 null
    @Column(name = "last_revisited_on")
    private LocalDate lastRevisitedOn;

    @Builder
    private MagazinePost(String instagramId, String caption, String title, String mediaType, String thumbnailUrl,
                         List<String> imageUrls, String permalink, Instant postedAt, boolean visible,
                         int likeCount) {
        this.instagramId = instagramId;
        this.caption = caption;
        this.title = title;
        this.mediaType = mediaType;
        this.thumbnailUrl = thumbnailUrl;
        this.imageUrls = imageUrls;
        this.permalink = permalink;
        this.postedAt = postedAt;
        this.imageObjectKeys = List.of();
        this.visible = visible;
        this.likeCount = likeCount;
    }

    // 새 게시물은 바로 노출한다(ADM-06).
    public static MagazinePost create(String instagramId, String caption, String title, String mediaType,
                                      String thumbnailUrl, List<String> imageUrls, String permalink,
                                      Instant postedAt, int likeCount) {
        return MagazinePost.builder()
                .instagramId(instagramId)
                .caption(caption)
                .title(title)
                .mediaType(mediaType)
                .thumbnailUrl(thumbnailUrl)
                .imageUrls(List.copyOf(imageUrls))
                .permalink(permalink)
                .postedAt(postedAt)
                .visible(true)
                .likeCount(likeCount)
                .build();
    }

    // 인스타에서 다시 읽은 내용으로 덮어쓴다. 관리자가 정한 노출 여부는 유지한다.
    public void updateFromInstagram(String caption, String title, String mediaType, String thumbnailUrl,
                                    List<String> imageUrls, String permalink, Instant postedAt,
                                    int likeCount) {
        this.caption = caption;
        this.title = title;
        this.mediaType = mediaType;
        this.thumbnailUrl = thumbnailUrl;
        this.imageUrls = List.copyOf(imageUrls);
        this.permalink = permalink;
        this.postedAt = postedAt;
        this.likeCount = likeCount;
    }

    // 홈 슬롯에 배정할 수 있는 게시물. 영상과 타이틀이 없는 게시물은 모든 슬롯에서 뺀다(HM-05).
    public boolean isAssignable() {
        return visible && title != null && !"VIDEO".equals(mediaType);
    }

    public void storeThumbnail(String objectKey) {
        this.thumbnailObjectKey = objectKey;
    }

    public boolean isCarousel() {
        return "CAROUSEL_ALBUM".equals(mediaType);
    }

    public void storeImages(List<String> objectKeys) {
        this.imageObjectKeys = List.copyOf(objectKeys);
    }

    // 이 게시물이 쓰는 스토리지 파일 전체
    public List<String> storedObjectKeys() {
        return Stream.concat(Stream.ofNullable(thumbnailObjectKey), imageObjectKeys.stream()).toList();
    }

    public void revisitOn(LocalDate date) {
        this.lastRevisitedOn = date;
    }

    public void updateVisible(boolean visible) {
        this.visible = visible;
    }
}
