package com.example.plimap.domain.track.service.command.impl;

import com.example.plimap.domain.track.dto.PlaybackFailureCache;
import com.example.plimap.domain.track.dto.SelectedTrackCache;
import com.example.plimap.domain.track.dto.TrackMetadataCache;
import com.example.plimap.domain.track.dto.request.TrackRequest;
import com.example.plimap.domain.track.dto.response.TrackResponse;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.exception.TrackErrorCode;
import com.example.plimap.domain.track.exception.TrackException;
import com.example.plimap.domain.track.repository.PlaybackFailureCacheRepository;
import com.example.plimap.domain.track.repository.SelectedTrackCacheRepository;
import com.example.plimap.domain.track.repository.TrackMetadataCacheRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.domain.track.service.command.TrackPlaybackPreparationService;
import com.example.plimap.domain.track.service.command.YoutubeCandidateValidator;
import com.example.plimap.global.external.youtube.YoutubeClientException;
import com.example.plimap.global.external.youtube.YoutubeSearchClient;
import com.example.plimap.global.external.youtube.dto.YoutubeSearchResponse;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TrackPlaybackPreparationServiceImpl
        implements TrackPlaybackPreparationService {

    private static final int MAX_RESULTS = 5;
    private static final String QUERY_SEPARATOR = " ";

    private final PlaybackFailureCacheRepository playbackFailureCacheRepository;
    private final SelectedTrackCacheRepository selectedTrackCacheRepository;
    private final TrackMetadataCacheRepository trackMetadataCacheRepository;
    private final YoutubeSearchClient youtubeSearchClient;
    private final TrackRepository trackRepository;

    @Override
    public TrackResponse.PlaybackPreparationResult prepare(
            TrackRequest.PlaybackPreparation request
    ) {
        Objects.requireNonNull(request, "request must not be null");

        // 이미 등록된 iTunes 곡이면 저장된 영상(관리자가 바꿨을 수 있음)이 기준이다. YouTube를 다시 검색하지 않는다.
        // 캐시는 이 영상과 같을 때만 믿는다. 교체 전에 저장된 선택·실패 캐시가 새 영상을 막거나 되살리지 않게 한다.
        Optional<String> storedVideoId = trackRepository.findByItunesTrackId(request.itunesTrackId())
                .map(Track::getProviderTrackId);

        Optional<PlaybackFailureCache> failure = findPlaybackFailure(request.itunesTrackId());
        if (failure.isPresent() && matchesStored(storedVideoId, failure.get().youtubeVideoId())) {
            throw new TrackException(TrackErrorCode.PLAYBACK_UNAVAILABLE);
        }

        Optional<SelectedTrackCache> cachedSelection = findSelection(request.itunesTrackId());
        if (cachedSelection.isPresent()) {
            if (matchesStored(storedVideoId, cachedSelection.get().youtubeVideoId())) {
                return TrackResponse.PlaybackPreparationResult.from(cachedSelection.get());
            }
            SelectedTrackCache replaced = cachedSelection.get().withYoutubeVideoId(storedVideoId.get());
            saveSelection(replaced);
            return TrackResponse.PlaybackPreparationResult.from(replaced);
        }

        TrackMetadataCache metadata = findMetadata(request.itunesTrackId());
        String youtubeVideoId = storedVideoId.orElseGet(() -> findVideoId(metadata));
        SelectedTrackCache selectedTrack = SelectedTrackCache.from(metadata, youtubeVideoId);
        saveSelection(selectedTrack);

        return TrackResponse.PlaybackPreparationResult.from(selectedTrack);
    }

    // 등록 전 곡은 비교할 영상이 없어 캐시를 그대로 믿는다.
    private static boolean matchesStored(Optional<String> storedVideoId, String cachedVideoId) {
        return storedVideoId.map(stored -> stored.equals(cachedVideoId)).orElse(true);
    }

    private Optional<PlaybackFailureCache> findPlaybackFailure(Long itunesTrackId) {
        try {
            return playbackFailureCacheRepository.findByItunesTrackId(itunesTrackId);
        } catch (DataAccessException exception) {
            throw new TrackException(TrackErrorCode.TRACK_CACHE_ERROR, exception);
        }
    }

    private Optional<SelectedTrackCache> findSelection(Long itunesTrackId) {
        try {
            return selectedTrackCacheRepository.findByItunesTrackId(itunesTrackId);
        } catch (DataAccessException exception) {
            throw new TrackException(TrackErrorCode.TRACK_CACHE_ERROR, exception);
        }
    }

    private TrackMetadataCache findMetadata(Long itunesTrackId) {
        try {
            return trackMetadataCacheRepository.findByItunesTrackId(itunesTrackId)
                    .orElseThrow(() -> new TrackException(
                            TrackErrorCode.TRACK_METADATA_CACHE_NOT_FOUND
                    ));
        } catch (DataAccessException exception) {
            throw new TrackException(TrackErrorCode.TRACK_CACHE_ERROR, exception);
        }
    }

    private String findVideoId(TrackMetadataCache metadata) {
        String query = metadata.artistName() + QUERY_SEPARATOR + metadata.title();
        Optional<String> videoId = selectVideoId(searchYoutube(query), metadata);
        if (videoId.isPresent()) {
            return videoId.get();
        }
        String genre = metadata.primaryGenreName();
        if (genre == null || genre.isBlank()) {
            throw new TrackException(TrackErrorCode.YOUTUBE_MATCH_NOT_FOUND);
        }
        return selectVideoId(searchYoutube(query + QUERY_SEPARATOR + genre.strip()), metadata)
                .orElseThrow(() -> new TrackException(TrackErrorCode.YOUTUBE_MATCH_NOT_FOUND));
    }

    private YoutubeSearchResponse searchYoutube(String query) {
        try {
            return youtubeSearchClient.search(query, MAX_RESULTS);
        } catch (YoutubeClientException exception) {
            throw new TrackException(TrackErrorCode.YOUTUBE_EXTERNAL_API_ERROR, exception);
        }
    }

    private Optional<String> selectVideoId(YoutubeSearchResponse response, TrackMetadataCache metadata) {
        return response.items().stream()
                .filter(candidate -> YoutubeCandidateValidator.matches(metadata, candidate))
                .map(YoutubeSearchResponse.Item::id)
                .map(YoutubeSearchResponse.Id::videoId)
                .findFirst();
    }

    private void saveSelection(SelectedTrackCache selectedTrack) {
        try {
            selectedTrackCacheRepository.save(selectedTrack);
        } catch (DataAccessException exception) {
            throw new TrackException(TrackErrorCode.TRACK_CACHE_ERROR, exception);
        }
    }
}
