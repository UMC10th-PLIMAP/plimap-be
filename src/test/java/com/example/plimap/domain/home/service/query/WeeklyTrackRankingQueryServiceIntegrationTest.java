package com.example.plimap.domain.home.service.query;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.home.entity.WeeklyTrackRankingItem;
import com.example.plimap.domain.home.entity.WeeklyTrackRankingSnapshot;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingItemRepository;
import com.example.plimap.domain.home.repository.WeeklyTrackRankingSnapshotRepository;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.support.PostgisContainerConfiguration;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
@Transactional
class WeeklyTrackRankingQueryServiceIntegrationTest {
    @Autowired private WeeklyTrackRankingQueryService service;
    @Autowired private WeeklyTrackRankingSnapshotRepository snapshots;
    @Autowired private WeeklyTrackRankingItemRepository items;
    @Autowired private TrackRepository tracks;
    @Autowired private EntityManager entityManager;
    @Autowired private EntityManagerFactory entityManagerFactory;

    @Test
    void 스냅샷이_없으면_기준일_null과_빈_목록을_반환한다() {
        assertThat(service.getWeeklyTopTracks().baseDate()).isNull();
        assertThat(service.getWeeklyTopTracks().tracks()).isEmpty();
    }

    @Test
    void 최신_빈_스냅샷은_이전_랭킹으로_대체하지_않는다() {
        var older = snapshot(LocalDate.of(2026, 11, 27));
        item(older, track("old"), 1, null, 0);
        snapshot(LocalDate.of(2026, 11, 28));
        entityManager.clear();

        var result = service.getWeeklyTopTracks();

        assertThat(result.baseDate()).isEqualTo(LocalDate.of(2026, 11, 28));
        assertThat(result.tracks()).isEmpty();
    }

    @Test
    void 최근_성공_스냅샷의_순위와_Track_메타데이터를_반환한다() {
        var snapshot = snapshot(LocalDate.of(2026, 11, 28));
        item(snapshot, track("second"), 2, null, 0);
        var firstTrack = track("first");
        item(snapshot, firstTrack, 1, "연남동", 2);
        entityManager.clear();

        var result = service.getWeeklyTopTracks();

        assertThat(result.tracks()).hasSize(2);
        assertThat(result.tracks()).extracting(t -> t.rank()).containsExactly(1, 2);
        assertThat(result.tracks().getFirst().youtubeVideoId()).isEqualTo(firstTrack.getProviderTrackId());
        assertThat(result.tracks().getFirst().title()).isEqualTo("제목-first");
        assertThat(result.tracks().getFirst().artist()).isEqualTo("가수");
        assertThat(result.tracks().getFirst().albumImageUrl()).isEqualTo("https://example.com/album.jpg");
        assertThat(result.tracks().getFirst().clipStartMs()).isEqualTo(60000);
        assertThat(result.tracks().getFirst().pinCount()).isEqualTo(3);
        assertThat(result.tracks().getFirst().representativeRegion()).isEqualTo("연남동");
        assertThat(result.tracks().getFirst().otherPlaceCount()).isEqualTo(2);
        assertThat(result.tracks().get(1).representativeRegion()).isNull();
        assertThat(result.tracks().get(1).otherPlaceCount()).isZero();
    }

    @Test
    void 배치가_다음날_실패해도_이전_성공_기준일을_반환한다() {
        var snapshot = snapshot(LocalDate.of(2026, 11, 25));
        item(snapshot, track("previous"), 1, null, 0);
        entityManager.clear();

        var result = service.getWeeklyTopTracks();

        assertThat(result.baseDate()).isEqualTo(LocalDate.of(2026, 11, 25));
        assertThat(result.tracks()).hasSize(1);
    }

    @Test
    void 아홉곡을_조회해도_스냅샷과_항목_두_쿼리만_실행한다() {
        var snapshot = snapshot(LocalDate.of(2026, 11, 28));
        for (int i = 1; i <= 9; i++) item(snapshot, track("video-" + i), i, null, 0);
        entityManager.flush();
        entityManager.clear();
        var stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();

        var result = service.getWeeklyTopTracks();

        assertThat(result.tracks()).hasSize(9);
        assertThat(stats.getPrepareStatementCount()).isEqualTo(2);
    }

    private WeeklyTrackRankingSnapshot snapshot(LocalDate date) {
        return snapshots.saveAndFlush(WeeklyTrackRankingSnapshot.create(date));
    }

    private Track track(String id) {
        return tracks.saveAndFlush(Track.create("YOUTUBE", id + UUID.randomUUID(), "제목-" + id,
                "가수", null, "https://example.com/album.jpg", null, 180000));
    }

    private void item(WeeklyTrackRankingSnapshot snapshot, Track track, int rank, String region, long other) {
        items.saveAndFlush(WeeklyTrackRankingItem.create(snapshot, track, (short) rank, 3, 3,
                region == null ? null : "11110", region, other, 60000));
    }
}
