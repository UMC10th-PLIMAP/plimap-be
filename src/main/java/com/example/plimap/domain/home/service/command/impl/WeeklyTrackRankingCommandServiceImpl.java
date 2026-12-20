package com.example.plimap.domain.home.service.command.impl;

import com.example.plimap.domain.home.dto.WeeklyTrackRankingPeriod;
import com.example.plimap.domain.home.dto.WeeklyRankingPolicy;
import com.example.plimap.domain.home.dto.WeeklyRankingResult;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingItem;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingSnapshot;
import com.example.plimap.domain.home.exception.HomeErrorCode;
import com.example.plimap.domain.home.exception.HomeException;
import com.example.plimap.domain.home.repository.RankingExcludedTrackRepository;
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
    private final RankingExcludedTrackRepository excludedTrackRepository;

    // 현재 스냅샷은 다시 만들지 않고 다음 배치부터 집계에서 뺀다(ADM-06 정책 3).
    @Override
    @Transactional
    public boolean excludeTrack(Long trackId, Long adminId, String reason) {
        if (entityManager.find(Track.class, trackId) == null) {
            throw new HomeException(HomeErrorCode.RANKING_TRACK_NOT_FOUND);
        }
        // 동시에 같은 곡을 제외해도 PK 충돌 없이 한 번만 들어가게 한다.
        return excludedTrackRepository.insertIfAbsent(trackId, adminId, reason, Instant.now()) > 0;
    }

    @Override
    @Transactional
    public boolean includeTrack(Long trackId) {
        return excludedTrackRepository.deleteByTrackId(trackId) > 0;
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public int aggregateAndSave(LocalDate baseDate) {
        return execute(baseDate, WeeklyRankingPolicy.REBUILD).itemCount();
    }

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public WeeklyRankingResult aggregateAndSave(LocalDate baseDate, WeeklyRankingPolicy policy) {
        return execute(baseDate, java.util.Objects.requireNonNull(policy));
    }

    private WeeklyRankingResult execute(LocalDate baseDate, WeeklyRankingPolicy policy) {
        var period = WeeklyTrackRankingPeriod.from(baseDate);
        if (!lockRepository.tryAcquire(baseDate)) {
            throw new HomeException(HomeErrorCode.WEEKLY_RANKING_ALREADY_RUNNING);
        }
        if (policy == WeeklyRankingPolicy.IF_ABSENT) {
            var completed = snapshotRepository.findByBaseDate(baseDate);
            if (completed.isPresent()) {
                return new WeeklyRankingResult(true,
                        itemRepository.findAllBySnapshotIdOrderByRankAsc(completed.get().getId()).size());
            }
        }
        var aggregates = queryRepository.aggregate(period);
        var snapshot = snapshotRepository.findByBaseDate(baseDate)
                .orElseGet(() -> snapshotRepository.save(WeeklyTrackRankingSnapshot.create(baseDate)));
        snapshotRepository.updateAggregationTimestamp(snapshot.getId(), Instant.now());
        itemRepository.deleteAllBySnapshotId(snapshot.getId());

        // 벌크 삭제가 영속성 컨텍스트를 clear하므로 참조를 다시 얻는다.
        var snapshotReference = snapshotRepository.getReferenceById(snapshot.getId());
        short rank = 1;
        for (var aggregate : aggregates) {
            itemRepository.save(WeeklyTrackRankingItem.create(snapshotReference,
                    entityManager.getReference(Track.class, aggregate.trackId()), rank++,
                    aggregate.pinCount(), aggregate.placeCount(), aggregate.representativeRegionCode(),
                    aggregate.representativeRegion(), aggregate.otherPlaceCount(), aggregate.clipStartMs()));
        }
        itemRepository.flush();
        return new WeeklyRankingResult(false, aggregates.size());
    }
}
