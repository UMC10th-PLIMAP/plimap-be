package com.example.plimap.domain.home.service.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import com.example.plimap.domain.home.dto.WeeklyTrackRankingAggregate;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingItem;
import com.example.plimap.domain.home.exception.HomeException;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingItemRepository;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingSnapshotRepository;
import com.example.plimap.domain.home.repository.lock.WeeklyTrackRankingLockRepository;
import com.example.plimap.domain.home.repository.query.WeeklyTrackRankingQueryRepository;
import com.example.plimap.domain.home.support.WeeklyRankingFixture;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
class WeeklyTrackRankingCommandServiceIntegrationTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 28);
    private static final Instant TIME = Instant.parse("2026-11-27T00:00:00Z");
    @Autowired private org.springframework.context.ApplicationContext context;
    @Autowired private WeeklyTrackRankingCommandService service;
    @Autowired private WeeklyTrackRankingSnapshotRepository snapshots;
    @Autowired private WeeklyTrackRankingItemRepository items;
    @MockitoSpyBean private WeeklyTrackRankingQueryRepository query;
    @Autowired private WeeklyTrackRankingLockRepository locks;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    private WeeklyRankingFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new WeeklyRankingFixture(jdbc);
    }

    @AfterEach
    void cleanUp() {
        reset(query);
        // 이 클래스 전용 Testcontainers DB의 자동화 테스트 데이터만 정리한다.
        jdbc.update("DELETE FROM weekly_track_ranking_item");
        jdbc.update("DELETE FROM weekly_track_ranking_snapshot");
        jdbc.update("DELETE FROM pin");
        jdbc.update("DELETE FROM place_track");
        jdbc.update("DELETE FROM track");
        jdbc.update("DELETE FROM place");
        jdbc.update("DELETE FROM member");
    }

    @Test
    void API_컨텍스트에_배치_구성이_등록되지_않는다() {
        // given & when & then
        assertThat(context.getBeansOfType(com.example.plimap.global.batch.WeeklyRankingBatchConfiguration.class)).isEmpty();
        assertThat(context.getBeansOfType(com.example.plimap.domain.notification.sse.NotificationHeartbeatScheduler.class)).hasSize(1);
    }

    @Test
    void 결과가_없어도_스냅샷을_저장하고_날짜별로_누적한다() {
        // given & when
        assertThat(service.aggregateAndSave(DATE)).isZero();
        assertThat(service.aggregateAndSave(DATE.minusDays(1))).isZero();

        // then
        assertThat(snapshots.count()).isEqualTo(2);
        assertThat(items.count()).isZero();
        assertThat(snapshots.findFirstByOrderByBaseDateDesc().orElseThrow().getBaseDate()).isEqualTo(DATE);
    }

    @Test
    void 재실행은_해당날짜만_교체하며_배치후_핀변경은_다음배치에서만_반영한다() {
        // given
        long track = fixture.track();
        long place = fixture.place("01", "동");
        long representative = fixture.pin(track, place, TIME, 10, 100);
        long other = fixture.pin(track, place, TIME, 1, 200);
        assertThat(service.aggregateAndSave(DATE)).isEqualTo(1);
        service.aggregateAndSave(DATE.minusDays(1));
        long snapshotId = snapshots.findByBaseDate(DATE).orElseThrow().getId();
        long oldSnapshotId = snapshots.findByBaseDate(DATE.minusDays(1)).orElseThrow().getId();
        long oldItemId = items.findAllBySnapshotIdOrderByRankAsc(oldSnapshotId).getFirst().getId();

        // when
        jdbc.update("UPDATE pin SET deleted_at = now(), like_count = 0 WHERE id = ?", representative);
        jdbc.update("UPDATE pin SET like_count = 20 WHERE id = ?", other);

        // then: 원본 변경 직후 스냅샷은 불변이다.
        assertThat(items.findAllBySnapshotIdOrderByRankAsc(snapshotId).getFirst().getClipStartMs()).isEqualTo(100);
        service.aggregateAndSave(DATE);
        var updated = items.findAllBySnapshotIdOrderByRankAsc(snapshotId).getFirst();
        assertThat(updated.getPinCount()).isEqualTo(1);
        assertThat(updated.getClipStartMs()).isEqualTo(200);
        assertThat(snapshots.count()).isEqualTo(2);
        assertThat(items.findAllBySnapshotIdOrderByRankAsc(oldSnapshotId).getFirst().getId()).isEqualTo(oldItemId);
        assertThat(items.findAllBySnapshotIdOrderByRankAsc(oldSnapshotId).getFirst().getClipStartMs()).isEqualTo(100);

        // when & then: 빈 결과 재실행도 기존 날짜의 Snapshot은 보존한다.
        jdbc.update("UPDATE pin SET report_count = 10 WHERE id = ?", other);
        assertThat(service.aggregateAndSave(DATE)).isZero();
        assertThat(items.findAllBySnapshotIdOrderByRankAsc(snapshotId)).isEmpty();
        assertThat(snapshots.findById(snapshotId)).isPresent();
        assertThat(items.findAllBySnapshotIdOrderByRankAsc(oldSnapshotId)).hasSize(1);
    }

    @Test
    void 상위9곡을_연속순위로_저장한다() {
        // given
        for (int i = 0; i < 11; i++) {
            fixture.pin(fixture.track(), fixture.place("01", "동"), TIME, 0, i);
        }

        // when
        assertThat(service.aggregateAndSave(DATE)).isEqualTo(9);

        // then
        long id = snapshots.findByBaseDate(DATE).orElseThrow().getId();
        assertThat(items.findAllBySnapshotIdOrderByRankAsc(id)).extracting(WeeklyTrackRankingItem::getRank)
                .containsExactly((short) 1, (short) 2, (short) 3, (short) 4, (short) 5,
                        (short) 6, (short) 7, (short) 8, (short) 9);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void 두번째_항목_저장실패시_부분저장을_롤백하고_기존성공결과를_보존한다(boolean rerun) {
        // given
        fixture.pin(fixture.track(), fixture.place("01", "동"), TIME, 0, 100);
        service.aggregateAndSave(DATE.minusDays(1));
        if (rerun) {
            service.aggregateAndSave(DATE);
        }
        long snapshotCount = snapshots.count();
        var previousItemIds = items.findAll().stream().map(WeeklyTrackRankingItem::getId).sorted().toList();
        fixture.pin(fixture.track(), fixture.place("02", "동2"), TIME, 0, 200);
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            List<WeeklyTrackRankingAggregate> results = (List<WeeklyTrackRankingAggregate>) invocation.callRealMethod();
            var second = results.get(1);
            // 첫 INSERT는 실제로 성공하고 두 번째 INSERT는 DB CHECK 제약에서 실패한다.
            return List.of(results.getFirst(), new WeeklyTrackRankingAggregate(second.trackId(),
                    second.pinCount(), second.placeCount(), second.representativeRegionCode(),
                    second.representativeRegion(), second.otherPlaceCount(), -1));
        }).when(query).aggregate(any());

        // when & then
        assertThatThrownBy(() -> service.aggregateAndSave(DATE))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("chk_weekly_track_ranking_item_clip_start_ms");
        assertThat(snapshots.count()).isEqualTo(snapshotCount);
        assertThat(items.findAll().stream().map(WeeklyTrackRankingItem::getId).sorted().toList())
                .isEqualTo(previousItemIds);
        assertThat(items.findAll()).allSatisfy(item -> {
            assertThat(item.getClipStartMs()).isEqualTo(100);
            assertThat(item.getPinCount()).isEqualTo(1);
        });
    }

    @Test
    void REPEATABLE_READ_조회시점_이후의_신고변경은_다음집계에서_반영한다() {
        // given
        long pin = fixture.pin(fixture.track(), fixture.place("01", "동"), TIME, 0, 123);
        doAnswer(invocation -> {
            assertThat(jdbc.queryForObject("SHOW transaction_isolation", String.class)).isEqualTo("repeatable read");
            newTransaction().executeWithoutResult(status ->
                    jdbc.update("UPDATE pin SET report_count = 10, clip_start_ms = 999 WHERE id = ?", pin));
            return invocation.callRealMethod();
        }).when(query).aggregate(any());

        // when: 잠금 쿼리에서 만들어진 DB 스냅샷을 집계까지 일관되게 사용한다.
        service.aggregateAndSave(DATE);

        // then
        long id = snapshots.findByBaseDate(DATE).orElseThrow().getId();
        assertThat(items.findAllBySnapshotIdOrderByRankAsc(id).getFirst().getClipStartMs()).isEqualTo(123);
        reset(query);
        assertThat(service.aggregateAndSave(DATE)).isZero();
    }

    @Test
    void 같은날짜_동시실행은_거부하고_잠금해제후_재실행할수있다() {
        // given & when
        newTransaction().executeWithoutResult(status -> {
            assertThat(locks.tryAcquire(DATE)).isTrue();

            // then: 서비스의 REQUIRES_NEW는 별도 DB 연결로 동일 잠금을 요청한다.
            assertThatThrownBy(() -> service.aggregateAndSave(DATE)).isInstanceOf(HomeException.class);
            assertThat(service.aggregateAndSave(DATE.minusDays(1))).isZero();
        });

        // then
        assertThat(service.aggregateAndSave(DATE)).isZero();
        assertThat(snapshots.count()).isEqualTo(2);
    }

    @Test
    void 자동실행은_빈_성공도_건너뛰고_명시적_재집계만_교체한다() {
        // given
        var policy = com.example.plimap.domain.home.dto.WeeklyRankingPolicy.IF_ABSENT;
        assertThat(service.aggregateAndSave(DATE, policy).skipped()).isFalse();
        long track = fixture.track();
        long place = fixture.place("01", "동");
        fixture.pin(track, place, TIME, 1, 100);
        // when & then
        assertThat(service.aggregateAndSave(DATE, policy).skipped()).isTrue();
        assertThat(items.count()).isZero();
        assertThat(service.aggregateAndSave(DATE,
                com.example.plimap.domain.home.dto.WeeklyRankingPolicy.REBUILD).itemCount()).isEqualTo(1);
        newTransaction().executeWithoutResult(status -> {
            assertThat(locks.tryAcquire(DATE)).isTrue();
            assertThatThrownBy(() -> service.aggregateAndSave(DATE, policy)).isInstanceOf(HomeException.class);
        });
    }

    private TransactionTemplate newTransaction() {
        var template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    @Test
    void 다른트랜잭션이_빈스냅샷을_갱신하면_오래된조회는_직렬화실패로_보호한다() {
        // given
        service.aggregateAndSave(DATE);
        long snapshotId = snapshots.findByBaseDate(DATE).orElseThrow().getId();
        Instant committedTime = Instant.parse("2026-12-01T00:00:00Z");
        doAnswer(invocation -> {
            // 최초 잠금 조회에서 생성한 DB 스냅샷보다 최신인 커밋을 별도 연결로 만든다.
            newTransaction().executeWithoutResult(status ->
                    snapshots.updateAggregationTimestamp(snapshotId, committedTime));
            return invocation.callRealMethod();
        }).when(query).aggregate(any());

        // when & then
        assertThatThrownBy(() -> service.aggregateAndSave(DATE))
                .isInstanceOf(DataAccessException.class)
                .hasStackTraceContaining("could not serialize access due to concurrent update");
        assertThat(snapshots.findById(snapshotId).orElseThrow().getUpdatedAt()).isEqualTo(committedTime);
        assertThat(items.findAllBySnapshotIdOrderByRankAsc(snapshotId)).isEmpty();
    }
}
