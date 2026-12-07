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
}
