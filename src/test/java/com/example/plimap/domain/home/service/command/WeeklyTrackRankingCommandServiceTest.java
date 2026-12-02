package com.example.plimap.domain.home.service.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.home.dto.WeeklyTrackRankingAggregate;
import com.example.plimap.domain.home.dto.WeeklyTrackRankingPeriod;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingItem;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingSnapshot;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingItemRepository;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingSnapshotRepository;
import com.example.plimap.domain.home.repository.lock.WeeklyTrackRankingLockRepository;
import com.example.plimap.domain.home.repository.query.WeeklyTrackRankingQueryRepository;
import com.example.plimap.domain.home.service.command.impl.WeeklyTrackRankingCommandServiceImpl;
import com.example.plimap.domain.track.entity.Track;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WeeklyTrackRankingCommandServiceTest {

    @Mock private WeeklyTrackRankingQueryRepository queryRepository;
    @Mock private WeeklyTrackRankingSnapshotRepository snapshotRepository;
    @Mock private WeeklyTrackRankingItemRepository itemRepository;
    @Mock private WeeklyTrackRankingLockRepository lockRepository;
    @Mock private EntityManager entityManager;
    @InjectMocks private WeeklyTrackRankingCommandServiceImpl service;

    @Test
    void 집계값과_대표핀_시작시각을_순위항목에_그대로_저장한다() {
        // given
        var date = LocalDate.of(2026, 11, 28);
        var snapshot = mock(WeeklyTrackRankingSnapshot.class);
        var track = mock(Track.class);
        when(lockRepository.tryAcquire(date)).thenReturn(true);
        when(queryRepository.aggregate(WeeklyTrackRankingPeriod.from(date))).thenReturn(List.of(
                new WeeklyTrackRankingAggregate(7L, 10, 4, "01", "역삼동", 3, 1234)));
        when(snapshotRepository.findByBaseDate(date)).thenReturn(Optional.of(snapshot));
        when(snapshot.getId()).thenReturn(1L);
        when(snapshotRepository.getReferenceById(1L)).thenReturn(snapshot);
        when(entityManager.getReference(Track.class, 7L)).thenReturn(track);

        // when
        assertThat(service.aggregateAndSave(date)).isEqualTo(1);

        // then
        var captor = ArgumentCaptor.forClass(WeeklyTrackRankingItem.class);
        verify(itemRepository).save(captor.capture());
        var saved = captor.getValue();
        assertThat(saved.getSnapshot()).isSameAs(snapshot);
        assertThat(saved.getTrack()).isSameAs(track);
        assertThat(saved.getRank()).isEqualTo((short) 1);
        assertThat(saved.getPinCount()).isEqualTo(10);
        assertThat(saved.getPlaceCount()).isEqualTo(4);
        assertThat(saved.getRepresentativeRegionCode()).isEqualTo("01");
        assertThat(saved.getRepresentativeRegion()).isEqualTo("역삼동");
        assertThat(saved.getOtherPlaceCount()).isEqualTo(3);
        assertThat(saved.getClipStartMs()).isEqualTo(1234);
    }

    @Test
    void 집계조회가_실패하면_기존스냅샷의_교체를_시작하지_않는다() {
        // given
        var date = LocalDate.of(2026, 11, 28);
        when(lockRepository.tryAcquire(date)).thenReturn(true);
        when(queryRepository.aggregate(any())).thenThrow(new IllegalStateException("집계 실패"));

        // when & then
        assertThatThrownBy(() -> service.aggregateAndSave(date)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(snapshotRepository, itemRepository, entityManager);
    }
}
