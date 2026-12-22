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

    // 캡션 첫 줄이 '-'(다음 줄에 문구) 또는 '- 문구' 형식일 때만 채운다. null이면 관리자 화면에 캡션 형식 경고를 띄운다.
    @Column(name = "title", length = 200)
    private String title;

    @Column(name = "media_type", nullable = false, length = 20)
    private String mediaType;

    @Column(name = "thumbnail_url")
    private String thumbnailUrl;

    // 캐러셀이면 슬라이드 이미지 전체, 아니면 대표 이미지 하나
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "image_urls", nullable = false)
    private List<String> imageUrls;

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

    // 홈 슬롯에 배정할 수 있는 게시물. 영상은 모든 슬롯에서 뺀다(HM-05).
    public boolean isAssignable() {
        return visible && !"VIDEO".equals(mediaType);
    }

    // 오래된 게시물도 PICK으로 나오므로 타이틀이 없는 게시물은 뺀다(HM-05).
    public boolean isPickable() {
        return isAssignable() && title != null;
    }

    public void revisitOn(LocalDate date) {
        this.lastRevisitedOn = date;
    }

    public void updateVisible(boolean visible) {
        this.visible = visible;
    }
}
