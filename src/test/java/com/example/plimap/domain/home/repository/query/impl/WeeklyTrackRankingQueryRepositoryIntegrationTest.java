package com.example.plimap.domain.home.repository.query.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.home.dto.WeeklyTrackRankingAggregate;
import com.example.plimap.domain.home.dto.WeeklyTrackRankingPeriod;
import com.example.plimap.domain.home.repository.query.WeeklyTrackRankingQueryRepository;
import com.example.plimap.domain.home.support.WeeklyRankingFixture;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
class WeeklyTrackRankingQueryRepositoryIntegrationTest {

    private static final WeeklyTrackRankingPeriod PERIOD = WeeklyTrackRankingPeriod.from(LocalDate.of(2026, 11, 28));
    private static final Instant TIME = PERIOD.startInclusive().plusSeconds(3600);
    @Autowired private WeeklyTrackRankingQueryRepository repository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;
    private WeeklyRankingFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new WeeklyRankingFixture(jdbc);
    }

    @ParameterizedTest
    @ValueSource(strings = {"UTC", "America/Los_Angeles"})
    void DB시간대와_무관하게_시작은_포함하고_종료와_기간밖_핀은_제외한다(String timezone) {
        // given
        jdbc.execute("SET LOCAL TIME ZONE '" + timezone + "'");
        long track = fixture.track();
        long place = fixture.place("01", "역삼동");
        fixture.pin(track, place, PERIOD.startInclusive().minusNanos(1000), 999, 999);
        fixture.pin(track, place, PERIOD.startInclusive(), 2, 100);
        fixture.pin(track, place, PERIOD.endExclusive().minusNanos(1000), 1, 200);
        fixture.pin(track, place, PERIOD.endExclusive(), 999, 999);

        // when
        var result = repository.aggregate(PERIOD);

        // then
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().pinCount()).isEqualTo(2);
        assertThat(result.getFirst().placeCount()).isEqualTo(1);
        assertThat(result.getFirst().clipStartMs()).isEqualTo(100);
    }

    @ParameterizedTest
    @ValueSource(strings = {"pin", "place_track", "place", "pin_report", "member_report"})
    void 비활성_핀은_모든_집계와_대표핀에서_제외된다(String condition) {
        // given
        long track = fixture.track();
        long valid = fixture.pin(track, fixture.place("01", "정상동"), TIME, 1, 100);
        long hidden = fixture.pin(track, fixture.place("02", "숨김동"), TIME.plusSeconds(1), 100, 999);
        switch (condition) {
            case "pin" -> jdbc.update("UPDATE pin SET deleted_at = now() WHERE id = ?", hidden);
            case "place_track" -> jdbc.update("UPDATE place_track SET deleted_at = now() WHERE id = (SELECT place_track_id FROM pin WHERE id = ?)", hidden);
            case "place" -> jdbc.update("UPDATE place SET deleted_at = now() WHERE id = (SELECT place_id FROM pin WHERE id = ?)", hidden);
            case "pin_report" -> {
                jdbc.update("UPDATE pin SET report_count = 9 WHERE id = ?", valid);
                jdbc.update("UPDATE pin SET report_count = 10 WHERE id = ?", hidden);
            }
            case "member_report" -> {
                jdbc.update("UPDATE member SET report_count = 9 WHERE id = (SELECT member_id FROM pin WHERE id = ?)", valid);
                jdbc.update("UPDATE member SET report_count = 10 WHERE id = (SELECT member_id FROM pin WHERE id = ?)", hidden);
            }
            default -> throw new IllegalArgumentException(condition);
        }

        // when
        var result = repository.aggregate(PERIOD).getFirst();

        // then
        assertThat(result.pinCount()).isEqualTo(1);
        assertThat(result.placeCount()).isEqualTo(1);
        assertThat(result.representativeRegionCode()).isEqualTo("01");
        assertThat(result.otherPlaceCount()).isZero();
        assertThat(result.clipStartMs()).isEqualTo(100);
    }

    @Test
    void 랭킹_제외_곡은_집계에서_빠진다() {
        // given
        long excluded = fixture.track();
        long kept = fixture.track();
        fixture.pin(excluded, fixture.place("01", "제외동"), TIME, 0, 0);
        fixture.pin(excluded, fixture.place("02", "제외동"), TIME, 0, 0);
        fixture.pin(kept, fixture.place("03", "정상동"), TIME, 0, 0);
        jdbc.update("INSERT INTO ranking_excluded_track(track_id, admin_id, created_at) VALUES (?, 1, now())", excluded);

        // when & then
        assertThat(repository.aggregate(PERIOD)).extracting(WeeklyTrackRankingAggregate::trackId).containsExactly(kept);
    }

    @Test
    void 정지회원과_비공개핀은_포함하고_누적_장소곡_카운터는_사용하지_않는다() {
        // given
        long pin = fixture.pin(fixture.track(), fixture.place("01", "정상동"), TIME, 0, 0);
        jdbc.update("UPDATE member SET status = 'SUSPENDED' WHERE id = (SELECT member_id FROM pin WHERE id = ?)", pin);
        jdbc.update("UPDATE place_track SET public_pin_count = 0, like_count = 0");

        // when & then
        assertThat(repository.aggregate(PERIOD).getFirst().pinCount()).isEqualTo(1);
    }

    @Test
    void 곡ID로_그룹화하고_핀수_장소수_최신시각_ID순으로_상위9곡을_정렬한다() {
        // given: 동일 제목/가수여도 서로 다른 Track ID는 별개 곡이다.
        List<Long> tracks = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            long track = fixture.track();
            tracks.add(track);
            fixture.pin(track, fixture.place("01", "동"), TIME, 0, i);
        }
        long mostPins = tracks.get(11);
        long morePlaces = tracks.get(10);
        long latest = tracks.get(9);
        long samePlace = jdbc.queryForObject("SELECT place_id FROM place_track WHERE track_id = ?", Long.class, mostPins);
        fixture.pin(mostPins, samePlace, TIME, 0, 0);
        fixture.pin(mostPins, samePlace, TIME, 0, 0);
        fixture.pin(morePlaces, fixture.place("02", "동2"), TIME, 0, 0);
        jdbc.update("UPDATE pin SET created_at = ? WHERE place_track_id IN (SELECT id FROM place_track WHERE track_id = ?)",
                java.sql.Timestamp.from(TIME.plusSeconds(1)), latest);
        // 핀 수 동률에서 장소 수 우선: 세 핀/세 장소인 곡을 추가한다.
        long placeWinner = tracks.get(8);
        fixture.pin(placeWinner, fixture.place("02", "동2"), TIME, 0, 0);
        fixture.pin(placeWinner, samePlace, TIME, 0, 0);

        // when
        var result = repository.aggregate(PERIOD);

        // then
        assertThat(result).extracting(WeeklyTrackRankingAggregate::trackId)
                .containsExactly(placeWinner, mostPins, morePlaces, latest,
                        tracks.get(0), tracks.get(1), tracks.get(2), tracks.get(3), tracks.get(4));
        assertThat(result.get(1).pinCount()).isEqualTo(3);
        assertThat(result.get(1).placeCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"pins", "places", "latest", "code"})
    void 대표지역은_핀수_장소수_최신시각_코드순으로_선정한다(String priority) {
        // given
        long track = fixture.track();
        long a = fixture.place("01", "가동");
        long b = fixture.place("02", "나동");
        fixture.pin(track, a, TIME, 1, 10);
        fixture.pin(track, b, TIME, 1, 20);
        String expected = "01";
        if (priority.equals("pins")) {
            fixture.pin(track, b, TIME.minusSeconds(1), 0, 0);
            expected = "02";
        } else if (priority.equals("places")) {
            fixture.pin(track, a, TIME, 0, 0);
            fixture.pin(track, fixture.place("02", "나동"), TIME.minusSeconds(1), 0, 0);
            expected = "02";
        } else if (priority.equals("latest")) {
            jdbc.update("UPDATE pin SET created_at = ? WHERE place_id = ?", java.sql.Timestamp.from(TIME.plusSeconds(1)), b);
            expected = "02";
        }

        // when
        var result = repository.aggregate(PERIOD).getFirst();

        // then
        assertThat(result.representativeRegionCode()).isEqualTo(expected);
        assertThat(result.representativeRegion()).isEqualTo(expected.equals("01") ? "가동" : "나동");
        assertThat(result.otherPlaceCount()).isEqualTo(1);
    }

    @Test
    void 지역정보가_일부_NULL이면_전체집계와_대표지역외_장소수에는_포함한다() {
        // given
        long track = fixture.track();
        fixture.pin(track, fixture.place("01", "역삼동"), TIME, 0, 0);
        long noCode = fixture.place(null, "이름만");
        fixture.pin(track, noCode, TIME, 9, 900);
        fixture.pin(track, noCode, TIME, 1, 0);
        fixture.pin(track, fixture.place("02", null), TIME, 0, 0);

        // when
        var result = repository.aggregate(PERIOD).getFirst();

        // then
        assertThat(result.pinCount()).isEqualTo(4);
        assertThat(result.placeCount()).isEqualTo(3);
        assertThat(result.representativeRegionCode()).isEqualTo("01");
        assertThat(result.otherPlaceCount()).isEqualTo(2);
        assertThat(result.clipStartMs()).isEqualTo(900);
    }

    @Test
    void 모든_지역정보가_유효하지_않으면_대표지역은_NULL이고_외부장소수는_0이다() {
        // given
        long track = fixture.track();
        fixture.pin(track, fixture.place(null, "이름만"), TIME, 0, 10);
        fixture.pin(track, fixture.place("02", null), TIME, 1, 20);

        // when
        var result = repository.aggregate(PERIOD).getFirst();

        // then
        assertThat(result.pinCount()).isEqualTo(2);
        assertThat(result.placeCount()).isEqualTo(2);
        assertThat(result.representativeRegionCode()).isNull();
        assertThat(result.representativeRegion()).isNull();
        assertThat(result.otherPlaceCount()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"likes", "latest", "id"})
    void 대표핀은_하트수_등록시각_ID순이며_대표지역_밖에서도_선정한다(String priority) {
        // given
        long track = fixture.track();
        long main = fixture.place("01", "대표동");
        fixture.pin(track, main, TIME, 0, 0);
        fixture.pin(track, main, TIME, 0, 0);
        fixture.pin(track, main, TIME, priority.equals("likes") ? 4 : 5, 100);
        fixture.pin(track, fixture.place("02", "다른동"),
                priority.equals("latest") ? TIME.plusSeconds(1) : TIME, 5, 500);

        // when
        var result = repository.aggregate(PERIOD).getFirst();

        // then
        assertThat(result.representativeRegionCode()).isEqualTo("01");
        assertThat(result.clipStartMs()).isEqualTo(500);
    }

    @Test
    void 집계쿼리의_실행계획을_자동화환경에서_기록한다() throws Exception {
        // given: 실제 운영 분포가 아닌 소규모 합성 데이터로 쿼리 계획을 검증한다.
        for (int i = 0; i < 12; i++) {
            long track = fixture.track();
            long place = fixture.place("01", "동");
            for (int j = 0; j < 10; j++) {
                fixture.pin(track, place, j == 0 ? TIME : TIME.minusSeconds(86400 * 30L), 0, 0);
            }
        }
        jdbc.execute("ANALYZE pin");
        jdbc.execute("ANALYZE place_track");
        jdbc.execute("ANALYZE place");
        jdbc.execute("ANALYZE member");

        // when
        List<?> plan = entityManager.createNativeQuery("EXPLAIN (ANALYZE, BUFFERS, FORMAT TEXT) "
                        + WeeklyTrackRankingQueryRepositoryImpl.AGGREGATE_SQL)
                .setParameter("startInclusive", PERIOD.startInclusive())
                .setParameter("endExclusive", PERIOD.endExclusive()).getResultList();

        // then
        String text = String.join("\n", plan.stream().map(Object::toString).toList());
        assertThat(text).contains("Execution Time", "CTE active_pins", "Limit",
                "CTE representative_regions", "CTE representative_pins");
        Path output = Path.of("build", "reports", "weekly-track-ranking-explain.txt");
        Files.createDirectories(output.getParent());
        Files.writeString(output, text);
    }
}
