package com.example.plimap.domain.track.dto;

import com.example.plimap.domain.track.entity.Track;
import java.util.List;
import java.util.Set;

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
    // 지정한 뒤 비활성화된 장르는 선택지에 없으므로 건너뛴다. 지정 값은 지우지 않아 다시 활성화하면 되살아난다.
    public Long resolvedGenreId(Set<Long> activeGenreIds) {
        if (genreOverrideId != null && activeGenreIds.contains(genreOverrideId)) {
            return genreOverrideId;
        }
        return mappedGenreId != null && activeGenreIds.contains(mappedGenreId) ? mappedGenreId : null;
    }

    public static TrackManagementInfo of(Track track, List<Long> itunesTrackIds, Long mappedGenreId,
                                         boolean playbackFailureCached) {
        return new TrackManagementInfo(track.getId(), track.getTitle(), track.getArtistName(), track.getAlbumTitle(),
                track.getAlbumImageUrl(), track.getProviderTrackId(), itunesTrackIds, track.getItunesGenre(),
                mappedGenreId, track.getGenreOverrideId(), playbackFailureCached);
    }
}
