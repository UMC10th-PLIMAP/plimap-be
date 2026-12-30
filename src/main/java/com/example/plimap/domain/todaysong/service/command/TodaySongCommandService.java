package com.example.plimap.domain.todaysong.service.command;

import com.example.plimap.domain.todaysong.dto.request.TodaySongRequest;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;

public interface TodaySongCommandService {

    TodaySongResponse.Created createTodaySong(Long memberId, TodaySongRequest.Create request);

    TodaySongResponse.MyReaction react(Long memberId, Long todaySongId, TodaySongRequest.Reaction request);

    void recordView(Long viewerId, Long todaySongId);

    void archiveTodaySong(Long memberId, Long todaySongId);

    void deleteTodaySong(Long memberId, Long todaySongId);
}
