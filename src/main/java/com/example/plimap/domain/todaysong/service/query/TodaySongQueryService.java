package com.example.plimap.domain.todaysong.service.query;

import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;

public interface TodaySongQueryService {

    TodaySongResponse.EmojiList getMoodEmojis(Long memberId);
    TodaySongResponse.HomeSlots getHomeSlots(Long memberId);

    TodaySongResponse.Detail getTodaySong(Long memberId, Long todaySongId);

    TodaySongResponse.ReactionList getReactions(Long memberId, Long todaySongId, String cursor, int pageSize);
}
