package com.example.plimap.domain.track.service.command.impl;

import com.example.plimap.domain.track.exception.TrackErrorCode;
import com.example.plimap.domain.track.exception.TrackException;
import com.example.plimap.domain.track.repository.GenreMappingRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.domain.track.service.command.TrackManagementCommandService;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class TrackManagementCommandServiceImpl implements TrackManagementCommandService {

    private final TrackRepository trackRepository;
    private final GenreMappingRepository genreMappingRepository;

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
}
