package com.example.plimap.domain.todaysong.repository.query;

import com.example.plimap.domain.todaysong.entity.TodaySong;
import java.time.Instant;
import java.util.List;

public interface TodaySongQueryRepository {

    List<TodaySong> findFollowingSlots(Long memberId, Instant now, int limit);

    List<TodaySong> findGenreRecommendedSlots(Long memberId, Instant now, List<Long> excludedMemberIds, int limit);

    List<TodaySong> findRecentSlots(Long memberId, Instant now, List<Long> excludedMemberIds, int limit);
}
