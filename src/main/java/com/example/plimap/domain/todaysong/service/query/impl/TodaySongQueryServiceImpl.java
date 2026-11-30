package com.example.plimap.domain.todaysong.service.query.impl;

import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.enums.TodaySongStatus;
import com.example.plimap.domain.todaysong.exception.TodaySongErrorCode;
import com.example.plimap.domain.todaysong.exception.TodaySongException;
import com.example.plimap.domain.todaysong.repository.TodaySongRepository;
import com.example.plimap.domain.todaysong.service.query.TodaySongQueryService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TodaySongQueryServiceImpl implements TodaySongQueryService {

    private final TodaySongRepository todaySongRepository;
    private final ProfileImageStorage profileImageStorage;
    private final Clock clock;

    @Override
    public TodaySongResponse.Detail getTodaySong(Long todaySongId) {
        TodaySong song = todaySongRepository
                .findVisibleById(todaySongId, TodaySongStatus.ACTIVE, clock.instant(), MemberStatus.ACTIVE)
                .orElseThrow(() -> new TodaySongException(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
        String profileImageUrl = profileImageStorage.getPublicUrlOrNull(song.getMember().getProfileImageObjectKey());
        return TodaySongResponse.Detail.from(song, profileImageUrl);
    }
}
