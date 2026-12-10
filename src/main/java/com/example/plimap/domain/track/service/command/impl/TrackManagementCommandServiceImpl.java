package com.example.plimap.domain.track.service.command.impl;

import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.exception.TrackErrorCode;
import com.example.plimap.domain.track.exception.TrackException;
import com.example.plimap.domain.track.repository.GenreMappingRepository;
import com.example.plimap.domain.track.repository.PlaybackFailureCacheRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.domain.track.service.command.TrackManagementCommandService;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class TrackManagementCommandServiceImpl implements TrackManagementCommandService {

    private final TrackRepository trackRepository;
    private final GenreMappingRepository genreMappingRepository;
    private final PlaybackFailureCacheRepository playbackFailureCacheRepository;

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
        // 같은 곡을 동시에 바꾸면 나중 요청이 앞 요청의 결과를 이전 영상으로 읽도록 행을 잠근다(활동 로그의 이전 영상).
        Track track = trackRepository.findByIdForUpdate(trackId)
                .orElseThrow(() -> new TrackException(TrackErrorCode.TRACK_NOT_FOUND));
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
        // 재생 준비는 지금 영상과 다른 선택·실패 캐시를 무시하므로 캐시 정리는 보조다.
        // 선택 캐시는 지우지 않는다: 곡을 고른 뒤 핀 등록 전인 사용자의 등록이 실패하지 않게 한다.
        // 옛 영상의 실패 캐시는 검색 목록의 재생 불가 표시가 바로 풀리도록 지운다.
        // 커밋 뒤 새 영상의 실패가 먼저 저장될 수 있어 옛 영상의 실패만 지운다.
        deleteFailuresAfterCommit(trackRepository.findItunesTrackIdsByTrackId(trackId), previous);
        return previous;
    }

    @Override
    public boolean clearPlaybackFailure(Long trackId) {
        getTrack(trackId);
        List<Long> itunesTrackIds = trackRepository.findItunesTrackIdsByTrackId(trackId);
        boolean cached = !itunesTrackIds.isEmpty()
                && !playbackFailureCacheRepository.findAllByItunesTrackIds(itunesTrackIds).isEmpty();
        if (cached) {
            deleteFailuresAfterCommit(itunesTrackIds, null);
        }
        return cached;
    }

    // 커밋 후에 지운다. 커밋 전에 지우면 활동 로그 저장이 실패해 롤백돼도 삭제는 되돌릴 수 없다.
    // 커밋 후 삭제가 실패해도 이미 커밋된 변경은 성공으로 두고 경고만 남긴다. 다시 지우려면 재생 실패 캐시 초기화를 부른다.
    // youtubeVideoId가 null이면 영상과 관계없이 지운다(관리자 초기화).
    private void deleteFailuresAfterCommit(List<Long> itunesTrackIds, String youtubeVideoId) {
        if (itunesTrackIds.isEmpty()) {
            return;
        }
        Runnable delete = () -> itunesTrackIds.forEach(itunesTrackId -> {
            try {
                if (youtubeVideoId == null) {
                    playbackFailureCacheRepository.deleteByItunesTrackId(itunesTrackId);
                } else {
                    playbackFailureCacheRepository.deleteByItunesTrackIdAndYoutubeVideoId(itunesTrackId,
                            youtubeVideoId);
                }
            } catch (RuntimeException exception) {
                log.warn("재생 실패 캐시 삭제 실패: itunesTrackId={}", itunesTrackId, exception);
            }
        });
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            delete.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                delete.run();
            }
        });
    }

    private Track getTrack(Long trackId) {
        return trackRepository.findById(trackId)
                .orElseThrow(() -> new TrackException(TrackErrorCode.TRACK_NOT_FOUND));
    }
}
