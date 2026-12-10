package com.example.plimap.domain.track.service.command.impl;

import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.dto.SelectedTrackCache;
import com.example.plimap.domain.track.dto.request.TrackCommand;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.exception.TrackErrorCode;
import com.example.plimap.domain.track.exception.TrackException;
import com.example.plimap.domain.track.repository.PlaceTrackRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.domain.track.service.command.AlbumImageUrlResolver;
import com.example.plimap.domain.track.service.command.TrackCommandService;
import com.example.plimap.domain.track.service.query.SelectedTrackCacheReader;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.auditing.AuditingHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TrackCommandServiceImpl implements TrackCommandService {

    private static final String YOUTUBE_PROVIDER = "YOUTUBE";

    private final TrackRepository trackRepository;
    private final PlaceTrackRepository placeTrackRepository;
    private final ObjectProvider<SelectedTrackCacheReader> selectedTrackCacheReaderProvider;
    private final AlbumImageUrlResolver albumImageUrlResolver;
    private final AuditingHandler auditingHandler;

    @Override
    @Transactional
    public void deletePlaceTracksWithoutPins(Collection<Long> placeTrackIds) {
        if (placeTrackIds.isEmpty()) {
            return;
        }
        // 곡 행을 ID 순으로 먼저 잠근 뒤 남은 핀을 센다. 동시에 같은 곡에 핀을 등록하는 요청(곡 행 잠금)과 직렬화되어,
        // 잠금을 얻은 뒤의 새 쿼리가 그 사이 커밋된 핀을 본다. 잠그지 않으면 새 핀이 있는데 곡이 삭제될 수 있다.
        placeTrackRepository.findAllByIdInAndDeletedAtIsNullOrderByIdAsc(placeTrackIds);
        List<PlaceTrack> emptyPlaceTracks = placeTrackRepository.findActiveWithoutActivePins(placeTrackIds);
        if (emptyPlaceTracks.isEmpty()) {
            return;
        }
        // 탈퇴로 핀까지 하드 삭제된 곡은 행도 지운다(정책 2-2). 소프트 삭제로 남기면 같은 곡 재등록 시 옛 좋아요와 함께 복원된다.
        // 삭제된 핀이 남은 곡은 pin FK가 CASCADE라 하드 삭제하면 그 핀까지 지워지므로 소프트 삭제한다.
        Set<Long> unreferencedIds = Set.copyOf(placeTrackRepository.findIdsWithoutAnyPin(placeTrackIds));
        emptyPlaceTracks.forEach(placeTrack -> {
            if (unreferencedIds.contains(placeTrack.getId())) {
                placeTrackRepository.delete(placeTrack);
            } else {
                placeTrack.delete();
            }
        });
    }

    @Override
    @Transactional
    public PlaceTrack getOrCreatePlaceTrack(Place place, TrackCommand.Create command) {
        Objects.requireNonNull(place, "place must not be null");
        Objects.requireNonNull(place.getId(), "place must be persisted");
        return getOrCreatePlaceTrack(place, getOrCreateTrack(command));
    }

    @Override
    @Transactional
    public Track getOrCreateTrack(TrackCommand.Create command) {
        Objects.requireNonNull(command, "command must not be null");

        SelectedTrackCache selectedTrack = getSelectedTrackCacheReader()
                .findByItunesTrackId(command.itunesTrackId())
                .orElseThrow(() -> new TrackException(TrackErrorCode.SELECTED_TRACK_CACHE_NOT_FOUND));
        String youtubeVideoId = getYoutubeVideoId(selectedTrack);

        // 같은 iTunes 곡이 이미 있으면 그 곡을 쓴다. 관리자가 영상을 교체한 곡이 선택 캐시의 옛 영상으로 갈라지지 않게 한다.
        Track track = trackRepository.findByItunesTrackId(selectedTrack.itunesTrackId())
                .or(() -> trackRepository.findByProviderAndProviderTrackId(YOUTUBE_PROVIDER, youtubeVideoId))
                .orElseGet(() -> createTrack(selectedTrack, youtubeVideoId));
        // 싱글판·앨범판처럼 다른 iTunes 곡이 같은 영상으로 한 곡이 돼도 ID를 모두 남긴다(관리자 캐시 초기화용).
        trackRepository.linkItunesTrack(selectedTrack.itunesTrackId(), track.getId());
        // 같은 iTunes 곡을 다른 영상으로 동시에 등록하면 연결은 먼저 된 곡만 남는다. 실제로 연결된 곡을 쓴다.
        Track linked = trackRepository.findByItunesTrackId(selectedTrack.itunesTrackId()).orElse(track);
        linked.recordItunesGenre(selectedTrack.primaryGenreName());
        return linked;
    }

    private SelectedTrackCacheReader getSelectedTrackCacheReader() {
        SelectedTrackCacheReader cacheReader = selectedTrackCacheReaderProvider.getIfAvailable();
        if (cacheReader == null) {
            throw new TrackException(TrackErrorCode.SELECTED_TRACK_CACHE_READER_NOT_AVAILABLE);
        }
        return cacheReader;
    }

    private Track createTrack(SelectedTrackCache selectedTrack, String youtubeVideoId) {
        String albumImageUrl = albumImageUrlResolver.resolve(selectedTrack.albumImageUrl());
        Track track = Track.create(
                YOUTUBE_PROVIDER,
                youtubeVideoId,
                selectedTrack.title(),
                selectedTrack.artistName(),
                selectedTrack.albumTitle(),
                albumImageUrl,
                selectedTrack.previewUrl(),
                selectedTrack.durationMs()
        );
        // Native INSERT는 JPA Auditing 리스너를 호출하지 않는다.
        auditingHandler.markCreated(track);
        trackRepository.insertIfAbsent(track);
        return trackRepository.findByProviderAndProviderTrackId(YOUTUBE_PROVIDER, youtubeVideoId)
                .orElseThrow();
    }

    private String getYoutubeVideoId(SelectedTrackCache selectedTrack) {
        if (selectedTrack.youtubeVideoId() == null || selectedTrack.youtubeVideoId().isBlank()) {
            throw new TrackException(TrackErrorCode.YOUTUBE_VIDEO_ID_NOT_FOUND);
        }
        return selectedTrack.youtubeVideoId();
    }

    private PlaceTrack getOrCreatePlaceTrack(Place place, Track track) {
        PlaceTrack activePlaceTrack = placeTrackRepository
                .findByPlace_IdAndTrack_IdAndDeletedAtIsNull(place.getId(), track.getId())
                .orElse(null);

        if (activePlaceTrack != null) {
            return activePlaceTrack;
        }

        PlaceTrack deletedPlaceTrack = placeTrackRepository
                .findFirstByPlace_IdAndTrack_IdAndDeletedAtIsNotNullOrderByIdDesc(
                        place.getId(),
                        track.getId()
                )
                .orElse(null);

        if (deletedPlaceTrack != null) {
            deletedPlaceTrack.restore();
            return deletedPlaceTrack;
        }

        return placeTrackRepository.save(PlaceTrack.create(place, track));
    }
}
