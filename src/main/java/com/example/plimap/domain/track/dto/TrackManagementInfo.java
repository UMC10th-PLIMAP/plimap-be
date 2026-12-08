package com.example.plimap.domain.track.dto;

import com.example.plimap.domain.track.entity.Track;
import java.util.List;

// 관리자 곡 관리(ADM-07)에 쓰는 곡 정보. mappedGenreId는 iTunes 장르의 매핑 표 값이다.
public record TrackManagementInfo(
        Long trackId,
        String title,
        String artistName,
        String albumTitle,
        String albumImageUrl,
        String youtubeVideoId,
        List<Long> itunesTrackIds,
        String itunesGenre,
        Long mappedGenreId,
        Long genreOverrideId,
        boolean playbackFailureCached
) {

    // 장르 결정 우선순위: 곡 단위 지정 → 매핑 표 → 없음(ADM-07 정책 2)
    public Long resolvedGenreId() {
        return genreOverrideId != null ? genreOverrideId : mappedGenreId;
    }

    public static TrackManagementInfo of(Track track, List<Long> itunesTrackIds, Long mappedGenreId,
                                         boolean playbackFailureCached) {
        return new TrackManagementInfo(track.getId(), track.getTitle(), track.getArtistName(), track.getAlbumTitle(),
                track.getAlbumImageUrl(), track.getProviderTrackId(), itunesTrackIds, track.getItunesGenre(),
                mappedGenreId, track.getGenreOverrideId(), playbackFailureCached);
    }
}
