package com.example.plimap.domain.home.service.query.impl;

import com.example.plimap.domain.home.dto.WeeklyRankingOverview;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.domain.home.entity.RankingExcludedTrack;
import com.example.plimap.domain.home.repository.RankingExcludedTrackRepository;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingItemRepository;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingSnapshotRepository;
import com.example.plimap.domain.home.service.query.WeeklyTrackRankingQueryService;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WeeklyTrackRankingQueryServiceImpl implements WeeklyTrackRankingQueryService {
    private final WeeklyTrackRankingSnapshotRepository snapshots;
    private final WeeklyTrackRankingItemRepository items;
    private final RankingExcludedTrackRepository excludedTracks;

    @Override
    public HomeResponse.WeeklyTopTracks getWeeklyTopTracks() {
        return snapshots.findFirstByOrderByBaseDateDesc()
                .map(snapshot -> new HomeResponse.WeeklyTopTracks(snapshot.getBaseDate(),
                        items.findWithTrackBySnapshotIdOrderByRankAsc(snapshot.getId()).stream()
                                .map(HomeResponse.WeeklyTopTrack::from).toList()))
                .orElseGet(() -> new HomeResponse.WeeklyTopTracks(null, List.of()));
    }

    @Override
    public WeeklyRankingOverview getRankingOverview() {
        List<RankingExcludedTrack> excluded = excludedTracks.findAllByOrderByCreatedAtDesc();
        Set<Long> excludedIds = excluded.stream().map(RankingExcludedTrack::getTrackId).collect(Collectors.toSet());
        List<WeeklyRankingOverview.ExcludedTrack> excludedItems =
                excluded.stream().map(WeeklyRankingOverview.ExcludedTrack::from).toList();
        return snapshots.findFirstByOrderByBaseDateDesc()
                .map(snapshot -> new WeeklyRankingOverview(snapshot.getBaseDate(), snapshot.getUpdatedAt(),
                        items.findWithTrackBySnapshotIdOrderByRankAsc(snapshot.getId()).stream()
                                .map(item -> WeeklyRankingOverview.RankedTrack.of(
                                        item, excludedIds.contains(item.getTrack().getId())))
                                .toList(),
                        excludedItems))
                .orElseGet(() -> new WeeklyRankingOverview(null, null, List.of(), excludedItems));
    }
}
