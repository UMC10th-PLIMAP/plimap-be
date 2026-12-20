package com.example.plimap.domain.home.service.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.example.plimap.domain.home.dto.WeeklyRankingOverview;
import com.example.plimap.domain.home.exception.HomeErrorCode;
import com.example.plimap.domain.home.exception.HomeException;
import com.example.plimap.domain.home.service.query.WeeklyTrackRankingQueryService;
import com.example.plimap.domain.home.support.WeeklyRankingFixture;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class WeeklyTrackRankingExclusionIntegrationTest {

    private static final Long ADMIN_ID = 99L;

    @Autowired private WeeklyTrackRankingCommandService commandService;
    @Autowired private WeeklyTrackRankingQueryService queryService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;
    private WeeklyRankingFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new WeeklyRankingFixture(jdbc);
    }

    @Test
    void 제외와_해제는_상태가_바뀔_때만_true를_돌려준다() {
        // given
        long track = fixture.track();

        // when & then
        assertThat(commandService.excludeTrack(track, ADMIN_ID, "반복 등록")).isTrue();
        assertThat(commandService.excludeTrack(track, ADMIN_ID, "다른 사유")).isFalse();
        entityManager.flush();
        entityManager.clear();

        WeeklyRankingOverview.ExcludedTrack excluded = queryService.getRankingOverview().excludedTracks().getFirst();
        assertThat(excluded.trackId()).isEqualTo(track);
        assertThat(excluded.reason()).isEqualTo("반복 등록");
        assertThat(excluded.adminId()).isEqualTo(ADMIN_ID);

        assertThat(commandService.includeTrack(track)).isTrue();
        assertThat(commandService.includeTrack(track)).isFalse();
        assertThat(queryService.getRankingOverview().excludedTracks()).isEmpty();
    }

    @Test
    void 없는_곡은_제외할_수_없다() {
        assertThatThrownBy(() -> commandService.excludeTrack(Long.MAX_VALUE, ADMIN_ID, null))
                .isInstanceOfSatisfying(HomeException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(HomeErrorCode.RANKING_TRACK_NOT_FOUND));
    }

    @Test
    void 현재_스냅샷에_남은_제외_곡을_표시한다() {
        // given: 기준일이 가장 늦은 스냅샷에 두 곡이 있고 그중 한 곡을 제외한다
        long excluded = fixture.track();
        long kept = fixture.track();
        Long snapshotId = jdbc.queryForObject(
                "INSERT INTO weekly_track_ranking_snapshot(base_date) VALUES ('2999-01-01') RETURNING id", Long.class);
        String item = """
                INSERT INTO weekly_track_ranking_item(snapshot_id, track_id, rank, pin_count, place_count,
                    other_place_count, clip_start_ms) VALUES (?, ?, ?, 3, 1, 0, 0)
                """;
        jdbc.update(item, snapshotId, excluded, 1);
        jdbc.update(item, snapshotId, kept, 2);
        commandService.excludeTrack(excluded, ADMIN_ID, null);
        entityManager.flush();
        entityManager.clear();

        // when
        WeeklyRankingOverview overview = queryService.getRankingOverview();

        // then
        assertThat(overview.baseDate()).hasToString("2999-01-01");
        assertThat(overview.aggregatedAt()).isNotNull();
        assertThat(overview.tracks()).extracting(WeeklyRankingOverview.RankedTrack::trackId,
                        WeeklyRankingOverview.RankedTrack::excluded)
                .containsExactly(tuple(excluded, true),
                        tuple(kept, false));
    }
}
