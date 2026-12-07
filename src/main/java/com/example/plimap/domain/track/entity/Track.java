package com.example.plimap.domain.track.entity;

import com.example.plimap.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(
        name = "track",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_track_provider_id",
                        columnNames = {"provider", "provider_track_id"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Track extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "provider", nullable = false, length = 30)
    private String provider;

    // 관리자 영상 교체(ADM-07)는 TrackRepository.updateProviderTrackId로만 한다.
    // updatable = false로 핀 등록 중 엔티티 저장이 교체를 되돌리지 않게 한다.
    @Column(name = "provider_track_id", nullable = false, length = 255, updatable = false)
    private String providerTrackId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "artist_name", nullable = false, length = 200)
    private String artistName;

    @Column(name = "album_title", length = 200)
    private String albumTitle;

    @Column(name = "album_image_url", length = 1000)
    private String albumImageUrl;

    @Column(name = "preview_url", length = 1000)
    private String previewUrl;

    @Column(name = "duration_ms")
    private Integer durationMs;

    // 곡 관리(ADM-07)용. 이 컬럼이 생기기 전에 만든 곡은 null이다.
    @Column(name = "itunes_track_id")
    private Long itunesTrackId;

    @Column(name = "itunes_genre", length = 100)
    private String itunesGenre;

    // 곡 단위 지정 장르(genre.id). 매핑 표보다 우선한다(ADM-07 정책 2).
    // TrackRepository.updateGenreOverride로만 바꾼다. updatable = false로 핀 등록 중 엔티티 저장이 관리자 지정을 되돌리지 않게 한다.
    @Column(name = "genre_override_id", updatable = false)
    private Long genreOverrideId;

    @Builder
    private Track(
            String provider,
            String providerTrackId,
            String title,
            String artistName,
            String albumTitle,
            String albumImageUrl,
            String previewUrl,
            Integer durationMs) {
        this.provider = provider;
        this.providerTrackId = providerTrackId;
        this.title = title;
        this.artistName = artistName;
        this.albumTitle = albumTitle;
        this.albumImageUrl = albumImageUrl;
        this.previewUrl = previewUrl;
        this.durationMs = durationMs;
    }

    public static Track create(
            String provider,
            String providerTrackId,
            String title,
            String artistName,
            String albumTitle,
            String albumImageUrl,
            String previewUrl,
            Integer durationMs) {
        return Track.builder()
                .provider(provider)
                .providerTrackId(providerTrackId)
                .title(title)
                .artistName(artistName)
                .albumTitle(albumTitle)
                .albumImageUrl(albumImageUrl)
                .previewUrl(previewUrl)
                .durationMs(durationMs)
                .build();
    }

    // 비어 있는 값만 채우고, 먼저 기록된 값은 바꾸지 않는다.
    // 장르 없는 캐시로 먼저 등록돼도 같은 iTunes 곡의 다음 등록 때 장르를 채운다.
    public void recordItunesInfo(Long itunesTrackId, String itunesGenre) {
        if (this.itunesTrackId == null) {
            this.itunesTrackId = itunesTrackId;
        }
        if (this.itunesGenre == null && this.itunesTrackId != null && this.itunesTrackId.equals(itunesTrackId)) {
            this.itunesGenre = itunesGenre;
        }
    }
}
