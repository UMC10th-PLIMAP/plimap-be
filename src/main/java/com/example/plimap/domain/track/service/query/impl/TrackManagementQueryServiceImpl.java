package com.example.plimap.domain.track.service.query.impl;

import com.example.plimap.domain.track.dto.GenreMappingSummary;
import com.example.plimap.domain.track.dto.TrackManagementInfo;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.exception.TrackErrorCode;
import com.example.plimap.domain.track.exception.TrackException;
import com.example.plimap.domain.track.repository.GenreMappingRepository;
import com.example.plimap.domain.track.repository.PlaybackFailureCacheRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.domain.track.service.query.TrackManagementQueryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrackManagementQueryServiceImpl implements TrackManagementQueryService {

    private final TrackRepository trackRepository;
    private final GenreMappingRepository genreMappingRepository;
    private final PlaybackFailureCacheRepository playbackFailureCacheRepository;

    @Override
    public List<GenreMappingSummary> findGenreMappingSummaries() {
        return genreMappingRepository.findSummaries();
    }

    @Override
    public TrackManagementInfo getTrackInfo(Long trackId) {
        Track track = trackRepository.findById(trackId)
                .orElseThrow(() -> new TrackException(TrackErrorCode.TRACK_NOT_FOUND));
        boolean playbackFailureCached = track.getItunesTrackId() != null
                && playbackFailureCacheRepository.findByItunesTrackId(track.getItunesTrackId()).isPresent();
        return TrackManagementInfo.of(track,
                genreMappingRepository.findMappedGenreId(track.getItunesGenre()).orElse(null), playbackFailureCached);
    }
}
