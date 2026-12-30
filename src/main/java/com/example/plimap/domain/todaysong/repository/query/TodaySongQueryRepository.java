package com.example.plimap.domain.todaysong.repository.query;

import com.example.plimap.domain.todaysong.entity.TodaySong;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TodaySongQueryRepository {

    Optional<TodaySong> findVisibleById(Long todaySongId, Long viewerId, Instant now);

    Optional<TodaySong> findReactionTargetForShare(Long todaySongId, Long viewerId);

    Optional<TodaySong> findViewTargetForShare(Long todaySongId, Long viewerId);

    List<SlotRow> findFollowingSlots(Long memberId, Instant now);

    List<SlotRow> findUnreadGenreRecommendedSlots(Long memberId, Instant now, List<Long> excludedMemberIds, int limit);

    List<SlotRow> findUnreadRecentSlots(Long memberId, Instant now, List<Long> excludedMemberIds, int limit);

    List<SlotRow> findRecentlyViewedSlots(Long memberId, Instant now, List<Long> excludedMemberIds, int limit);

    record SlotRow(TodaySong song, Instant viewedAt) {}
}
