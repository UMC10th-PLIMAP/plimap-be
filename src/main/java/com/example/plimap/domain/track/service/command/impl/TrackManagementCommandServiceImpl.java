package com.example.plimap.domain.track.service.command.impl;

import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.exception.TrackErrorCode;
import com.example.plimap.domain.track.exception.TrackException;
import com.example.plimap.domain.track.repository.GenreMappingRepository;
import com.example.plimap.domain.track.repository.PlaybackFailureCacheRepository;
import com.example.plimap.domain.track.repository.SelectedTrackCacheRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.domain.track.service.command.TrackManagementCommandService;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
@Transactional
public class TrackManagementCommandServiceImpl implements TrackManagementCommandService {

    private final TrackRepository trackRepository;
    private final GenreMappingRepository genreMappingRepository;
    private final PlaybackFailureCacheRepository playbackFailureCacheRepository;
    private final SelectedTrackCacheRepository selectedTrackCacheRepository;

    @Override
    public void saveGenreMapping(String itunesGenre, Long genreId, Long adminId) {
        genreMappingRepository.upsert(itunesGenre, genreId, adminId, Instant.now());
    }

    @Override
    public void overrideGenre(Long trackId, Long genreId) {
        if (trackRepository.updateGenreOverride(trackId, genreId) == 0) {
            throw new TrackException(TrackErrorCode.TRACK_NOT_FOUND);
        }
    }

    @Override
    public String changeYoutubeVideo(Long trackId, String youtubeVideoId) {
        Track track = getTrack(trackId);
        String previous = track.getProviderTrackId();
        if (previous.equals(youtubeVideoId)) {
            return previous;
        }
        // 다른 곡과 합치는 일은 하지 않는다. 같은 영상을 쓰는 곡이 이미 있으면 거절한다(uk_track_provider_id).
        if (trackRepository.existsByProviderAndProviderTrackId(track.getProvider(), youtubeVideoId)) {
            throw new TrackException(TrackErrorCode.YOUTUBE_VIDEO_ALREADY_USED);
        }
        try {
            trackRepository.updateProviderTrackId(trackId, youtubeVideoId);
        } catch (DataIntegrityViolationException exception) {
            // 확인과 변경 사이에 다른 요청이 같은 영상을 먼저 쓴 경우
            throw new TrackException(TrackErrorCode.YOUTUBE_VIDEO_ALREADY_USED, exception);
        }
        if (track.getItunesTrackId() != null) {
            clearCachesAfterCommit(track.getItunesTrackId());
        }
        return previous;
    }

    // 커밋 전에 지우면 그 사이 재생 준비가 커밋 전 옛 영상을 다시 선택 캐시에 넣을 수 있어 커밋 후에 지운다.
    private void clearCachesAfterCommit(Long itunesTrackId) {
        Runnable clear = () -> {
            playbackFailureCacheRepository.deleteByItunesTrackId(itunesTrackId);
            selectedTrackCacheRepository.deleteByItunesTrackId(itunesTrackId);
        };
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            clear.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                clear.run();
            }
        });
    }

    @Override
    public boolean clearPlaybackFailure(Long trackId) {
        Long itunesTrackId = getTrack(trackId).getItunesTrackId();
        return itunesTrackId != null && playbackFailureCacheRepository.deleteByItunesTrackId(itunesTrackId);
    }

    private Track getTrack(Long trackId) {
        return trackRepository.findById(trackId)
                .orElseThrow(() -> new TrackException(TrackErrorCode.TRACK_NOT_FOUND));
    }
}
