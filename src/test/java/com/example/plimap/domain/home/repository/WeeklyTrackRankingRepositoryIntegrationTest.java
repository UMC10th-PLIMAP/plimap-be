package com.example.plimap.domain.home.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.plimap.domain.home.entity.WeeklyTrackRankingItem;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingSnapshot;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class WeeklyTrackRankingRepositoryIntegrationTest {

    private static final LocalDate BASE_DATE = LocalDate.of(2026, 11, 30);

    @Autowired
    private WeeklyTrackRankingSnapshotRepository snapshotRepository;
    @Autowired
    private WeeklyTrackRankingItemRepository itemRepository;
    @Autowired
    private TrackRepository trackRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void 스냅샷과_항목의_모든_필드를_저장하고_조회한다() {
        // given
        var snapshot = saveSnapshot(BASE_DATE);
        var track = saveTrack();
        var item = WeeklyTrackRankingItem.create(snapshot, track, (short) 1,
                5_000_000_000L, 3_000_000_000L, "11680", "서울 강남구", 2_999_999_999L, 15000);

        // when
        itemRepository.saveAndFlush(item);
        entityManager.clear();
        var loaded = itemRepository.findById(item.getId()).orElseThrow();
        var loadedSnapshot = snapshotRepository.findByBaseDate(BASE_DATE).orElseThrow();

        // then
        assertThat(loadedSnapshot.getId()).isEqualTo(snapshot.getId());
        assertThat(loadedSnapshot.getCreatedAt()).isNotNull();
        assertThat(loadedSnapshot.getUpdatedAt()).isNotNull();
        assertThat(loaded.getSnapshot().getId()).isEqualTo(snapshot.getId());
        assertThat(loaded.getTrack().getId()).isEqualTo(track.getId());
        assertThat(loaded.getTrack().getProviderTrackId()).isEqualTo(track.getProviderTrackId());
        assertThat(loaded.getRank()).isEqualTo((short) 1);
        assertThat(loaded.getPinCount()).isEqualTo(5_000_000_000L);
        assertThat(loaded.getPlaceCount()).isEqualTo(3_000_000_000L);
        assertThat(loaded.getOtherPlaceCount()).isEqualTo(2_999_999_999L);
        assertThat(loaded.getRepresentativeRegionCode()).isEqualTo("11680");
        assertThat(loaded.getRepresentativeRegion()).isEqualTo("서울 강남구");
        assertThat(loaded.getClipStartMs()).isEqualTo(15000);
    }

    @Test
    void 항목이_없는_스냅샷도_누적하고_생성순서와_무관하게_최신_기준일을_조회한다() {
        // given
        var latest = saveSnapshot(BASE_DATE);
        var older = saveSnapshot(BASE_DATE.minusDays(1));

        // when
        entityManager.clear();

        // then
        assertThat(snapshotRepository.findByBaseDate(BASE_DATE)).isPresent();
        assertThat(snapshotRepository.findByBaseDate(BASE_DATE.minusDays(1))).isPresent();
        assertThat(snapshotRepository.findFirstByOrderByBaseDateDesc().orElseThrow().getId())
                .isEqualTo(latest.getId());
        assertThat(itemRepository.findAllBySnapshotIdOrderByRankAsc(latest.getId())).isEmpty();
        assertThat(itemRepository.findAllBySnapshotIdOrderByRankAsc(older.getId())).isEmpty();
    }

    @Test
    void 스냅샷이_없으면_빈_조회_결과를_반환한다() {
        // given & when & then
        assertThat(snapshotRepository.findByBaseDate(BASE_DATE)).isEmpty();
        assertThat(snapshotRepository.findFirstByOrderByBaseDateDesc()).isEmpty();
    }

    @Test
    void 동일_기준일의_스냅샷_중복을_방지한다() {
        // given
        saveSnapshot(BASE_DATE);

        // when & then
        assertThatThrownBy(() -> saveSnapshot(BASE_DATE))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 항목을_순위_오름차순으로_조회하고_대표_지역_NULL을_허용한다() {
        // given
        var snapshot = saveSnapshot(BASE_DATE);
        saveItem(snapshot, saveTrack(), 9);
        saveItem(snapshot, saveTrack(), 1);
        saveItem(snapshot, saveTrack(), 5);
        entityManager.clear();

        // when
        var items = itemRepository.findAllBySnapshotIdOrderByRankAsc(snapshot.getId());

        // then
        assertThat(items).extracting(WeeklyTrackRankingItem::getRank)
                .containsExactly((short) 1, (short) 5, (short) 9);
        assertThat(items).allSatisfy(item -> {
            assertThat(item.getRepresentativeRegionCode()).isNull();
            assertThat(item.getRepresentativeRegion()).isNull();
        });
    }

    @Test
    void 동일_스냅샷의_순위_중복을_방지한다() {
        // given
        var snapshot = saveSnapshot(BASE_DATE);
        saveItem(snapshot, saveTrack(), 1);
        var anotherTrack = saveTrack();

        // when & then
        assertThatThrownBy(() -> saveItem(snapshot, anotherTrack, 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 동일_스냅샷의_곡_중복을_방지한다() {
        // given
        var snapshot = saveSnapshot(BASE_DATE);
        var track = saveTrack();
        saveItem(snapshot, track, 1);

        // when & then
        assertThatThrownBy(() -> saveItem(snapshot, track, 2))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 같은_날짜의_항목을_교체해도_다른_날짜의_스냅샷과_항목은_유지된다() {
        // given
        var snapshot = saveSnapshot(BASE_DATE);
        var older = saveSnapshot(BASE_DATE.minusDays(1));
        var track = saveTrack();
        var original = saveItem(snapshot, track, 1);
        var retained = saveItem(older, track, 1);

        // when
        int deleted = itemRepository.deleteAllBySnapshotId(snapshot.getId());
        var replacement = saveItem(snapshot, track, 1);
        entityManager.clear();

        // then
        assertThat(deleted).isEqualTo(1);
        assertThat(itemRepository.findById(original.getId())).isEmpty();
        assertThat(itemRepository.findAllBySnapshotIdOrderByRankAsc(snapshot.getId()))
                .extracting(WeeklyTrackRankingItem::getId).containsExactly(replacement.getId());
        assertThat(itemRepository.findAllBySnapshotIdOrderByRankAsc(older.getId()))
                .extracting(WeeklyTrackRankingItem::getId).containsExactly(retained.getId());
        assertThat(snapshotRepository.findByBaseDate(BASE_DATE).orElseThrow().getId())
                .isEqualTo(snapshot.getId());
        assertThat(snapshotRepository.findByBaseDate(BASE_DATE.minusDays(1)).orElseThrow().getId())
                .isEqualTo(older.getId());
    }

    @Test
    void 재집계_결과가_없으면_항목만_삭제하고_스냅샷은_보관한다() {
        // given
        var snapshot = saveSnapshot(BASE_DATE);
        saveItem(snapshot, saveTrack(), 1);

        // when
        itemRepository.deleteAllBySnapshotId(snapshot.getId());

        // then
        assertThat(snapshotRepository.findByBaseDate(BASE_DATE)).isPresent();
        assertThat(itemRepository.findAllBySnapshotIdOrderByRankAsc(snapshot.getId())).isEmpty();
        assertThat(itemRepository.deleteAllBySnapshotId(snapshot.getId())).isZero();
    }

    @ParameterizedTest
    @CsvSource({
            "0, 1, 1, 0, 0, rank", "10, 1, 1, 0, 0, rank",
            "1, 0, 1, 0, 0, pin_count", "1, -1, 1, 0, 0, pin_count",
            "1, 2, 0, 0, 0, place_count", "1, 2, 3, 0, 0, place_count",
            "1, 2, 1, -1, 0, other_place_count", "1, 2, 1, 2, 0, other_place_count",
            "1, 1, 1, 0, -1, clip_start_ms"
    })
    void DB가_유효하지_않은_집계값을_거부한다(
            int rank, long pinCount, long placeCount, long otherPlaceCount, int clipStartMs,
            String constraint) {
        // given
        var snapshot = saveSnapshot(BASE_DATE);
        var track = saveTrack();

        // when & then
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO weekly_track_ranking_item
                    (snapshot_id, track_id, rank, pin_count, place_count, other_place_count, clip_start_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, snapshot.getId(), track.getId(), rank, pinCount, placeCount, otherPlaceCount, clipStartMs))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_weekly_track_ranking_item_" + constraint);
    }

    @ParameterizedTest
    @CsvSource({"1, 1, 1, 0, 0", "9, 2, 2, 2, 2147483647"})
    void DB가_집계값의_유효한_경계를_허용한다(
            short rank, long pinCount, long placeCount, long otherPlaceCount, int clipStartMs) {
        // given
        var item = WeeklyTrackRankingItem.create(saveSnapshot(BASE_DATE), saveTrack(), rank,
                pinCount, placeCount, null, null, otherPlaceCount, clipStartMs);

        // when
        itemRepository.saveAndFlush(item);
        entityManager.clear();

        // then
        assertThat(itemRepository.findById(item.getId())).isPresent();
    }

    @ParameterizedTest
    @ValueSource(strings = {"snapshot_id", "track_id", "rank", "pin_count", "place_count",
            "other_place_count", "clip_start_ms"})
    void DB가_항목의_필수값_NULL을_거부한다(String column) {
        // given
        var item = saveItem(saveSnapshot(BASE_DATE), saveTrack(), 1);

        // when & then
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE weekly_track_ranking_item SET " + column + " = NULL WHERE id = ?", item.getId()))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining(column);
    }

    @ParameterizedTest
    @ValueSource(strings = {"base_date", "created_at", "updated_at"})
    void DB가_스냅샷의_필수값_NULL을_거부한다(String column) {
        // given
        var snapshot = saveSnapshot(BASE_DATE);

        // when & then
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE weekly_track_ranking_snapshot SET " + column + " = NULL WHERE id = ?", snapshot.getId()))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining(column);
    }

    @ParameterizedTest
    @CsvSource({"snapshot_id, snapshot", "track_id, track"})
    void DB가_존재하지_않는_외래키를_거부한다(String column, String constraint) {
        // given
        var item = saveItem(saveSnapshot(BASE_DATE), saveTrack(), 1);

        // when & then
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE weekly_track_ranking_item SET " + column + " = -1 WHERE id = ?", item.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_weekly_track_ranking_item_" + constraint);
    }

    private WeeklyTrackRankingSnapshot saveSnapshot(LocalDate baseDate) {
        return snapshotRepository.saveAndFlush(WeeklyTrackRankingSnapshot.create(baseDate));
    }

    private Track saveTrack() {
        return trackRepository.saveAndFlush(Track.create("YOUTUBE", UUID.randomUUID().toString(),
                "테스트 곡", "테스트 가수", null, null, null, 180000));
    }

    private WeeklyTrackRankingItem saveItem(WeeklyTrackRankingSnapshot snapshot, Track track, int rank) {
        return itemRepository.saveAndFlush(WeeklyTrackRankingItem.create(snapshot, track, (short) rank,
                3, 2, null, null, 1, 0));
    }
}
