package com.example.plimap.domain.home.service.command.impl;

import com.example.plimap.domain.home.dto.WeeklyTrackRankingPeriod;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingItem;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingSnapshot;
import com.example.plimap.domain.home.exception.HomeErrorCode;
import com.example.plimap.domain.home.exception.HomeException;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingItemRepository;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingSnapshotRepository;
import com.example.plimap.domain.home.repository.lock.WeeklyTrackRankingLockRepository;
import com.example.plimap.domain.home.repository.query.WeeklyTrackRankingQueryRepository;
import com.example.plimap.domain.home.service.command.WeeklyTrackRankingCommandService;
import com.example.plimap.domain.track.entity.Track;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WeeklyTrackRankingCommandServiceImpl implements WeeklyTrackRankingCommandService {

    private final WeeklyTrackRankingQueryRepository queryRepository;
    private final WeeklyTrackRankingSnapshotRepository snapshotRepository;
    private final WeeklyTrackRankingItemRepository itemRepository;
    private final WeeklyTrackRankingLockRepository lockRepository;
    private final EntityManager entityManager;

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public int aggregateAndSave(LocalDate baseDate) {
        var period = WeeklyTrackRankingPeriod.from(baseDate);
        if (!lockRepository.tryAcquire(baseDate)) {
            throw new HomeException(HomeErrorCode.WEEKLY_RANKING_ALREADY_RUNNING);
        }
        var aggregates = queryRepository.aggregate(period);
        var snapshot = snapshotRepository.findByBaseDate(baseDate)
                .orElseGet(() -> snapshotRepository.save(WeeklyTrackRankingSnapshot.create(baseDate)));
        snapshotRepository.updateAggregationTimestamp(snapshot.getId(), Instant.now());
        itemRepository.deleteAllBySnapshotId(snapshot.getId());

        // 벌크 삭제가 영속성 컨텍스트를 clear하므로 참조를 다시 얻는다. Track 조회 N+1은 없다.
        var snapshotReference = snapshotRepository.getReferenceById(snapshot.getId());
        short rank = 1;
        for (var aggregate : aggregates) {
            itemRepository.save(WeeklyTrackRankingItem.create(snapshotReference,
                    entityManager.getReference(Track.class, aggregate.trackId()), rank++,
                    aggregate.pinCount(), aggregate.placeCount(), aggregate.representativeRegionCode(),
                    aggregate.representativeRegion(), aggregate.otherPlaceCount(), aggregate.clipStartMs()));
        }
        itemRepository.flush();
        return aggregates.size();
    }
}
