package com.example.plimap.domain.track.repository;

import com.example.plimap.domain.track.dto.PlaybackFailureCache;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public interface PlaybackFailureCacheRepository {

    Optional<PlaybackFailureCache> findByItunesTrackId(Long itunesTrackId);

    Map<Long, PlaybackFailureCache> findAllByItunesTrackIds(Collection<Long> itunesTrackIds);

    void save(PlaybackFailureCache playbackFailure);

    // 지웠으면 true(관리자 재생 실패 캐시 초기화, ADM-07)
    boolean deleteByItunesTrackId(Long itunesTrackId);

    // 저장된 실패가 이 영상의 것일 때만 지운다(영상 교체 뒤 새 영상의 실패를 지우지 않게, ADM-07)
    boolean deleteByItunesTrackIdAndYoutubeVideoId(Long itunesTrackId, String youtubeVideoId);
}
