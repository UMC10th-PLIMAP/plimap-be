package com.example.plimap.domain.place.repository.query;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.pin.repository.query.PinQueryRepository;
import com.example.plimap.domain.place.enums.HotPlaceSort;
import com.example.plimap.support.PostgisContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
@Transactional
class HotPlaceQueryRepositoryIntegrationTest {

    private static final double LATITUDE = 37.5283;
    private static final double LONGITUDE = 126.9326;

    @Autowired private HotPlaceQueryRepository repository;
    @Autowired private PinQueryRepository pinRepository;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void 인기순과_최신순은_각각_PIN수와_최신_등록시각으로_정렬한다() {
        Long viewer = member();
        Long popular = place("인기", 200);
        Long recent = place("최신", 100);
        pin(popular, member(), 1, "2026-01-01T00:00:00Z", "old");
        pin(popular, member(), 1, "2026-01-02T00:00:00Z", "older");
        pin(recent, member(), 1, "2026-01-03T00:00:00Z", "new");

        var byPopularity = repository.findGlobal(viewer, LATITUDE, LONGITUDE,
                HotPlaceSort.POPULAR);
        var byLatest = repository.findGlobal(viewer, LATITUDE, LONGITUDE,
                HotPlaceSort.LATEST);

        assertThat(byPopularity).extracting(candidate -> candidate.placeId())
                .containsExactly(popular, recent);
        assertThat(byPopularity).extracting(candidate -> candidate.activePinCount())
                .containsExactly(2L, 1L);
        assertThat(byLatest).extracting(candidate -> candidate.placeId())
                .containsExactly(recent, popular);
    }

    @Test
    void 지역_범위와_DB_최대_12개를_적용한다() {
        Long viewer = member();
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            Long id = place("장소 " + i, 10 + i);
            ids.add(id);
            pin(id, member(), 0, "2026-01-01T00:00:00Z", "comment");
        }
        Long outsideRegion = place("다른 지역의 인기 장소", 5);
        jdbc.update("""
                UPDATE place SET administrative_region_code = '2635051000',
                    sido = '부산광역시', sigungu = '해운대구', eup_myeon_dong = '우1동'
                WHERE id = ?
                """, outsideRegion);
        pin(outsideRegion, member(), 0, "2026-01-03T00:00:00Z", "outside 1");
        pin(outsideRegion, member(), 0, "2026-01-03T00:00:00Z", "outside 2");

        var region3 = repository.findRegion3(viewer, "1168010100", LATITUDE, LONGITUDE,
                HotPlaceSort.POPULAR);
        var region2 = repository.findRegion2(viewer, "서울특별시", "강남구", LATITUDE,
                LONGITUDE, HotPlaceSort.POPULAR);
        var region1 = repository.findRegion1(viewer, "서울특별시", LATITUDE, LONGITUDE,
                HotPlaceSort.POPULAR);
        var latest = repository.findRegion3(viewer, "1168010100", LATITUDE, LONGITUDE,
                HotPlaceSort.LATEST);

        for (var result : List.of(region3, region2, region1, latest)) {
            assertThat(result).hasSize(12);
            assertThat(result).extracting(candidate -> candidate.placeId())
                    .containsExactlyElementsOf(ids.subList(0, 12));
            assertThat(result).extracting(candidate -> candidate.placeId())
                    .doesNotContain(outsideRegion);
        }
    }

    @Test
    void 차단과_신고된_PIN은_집계와_대표_PIN에서_함께_제외한다() {
        Long viewer = member();
        Long blocked = member();
        Long visible = member();
        Long onlyBlocked = place("차단한 PIN만", 10);
        Long mixed = place("섞인 장소", 20);
        pin(onlyBlocked, blocked, 100, "2026-01-03T00:00:00Z", "hidden");
        pin(mixed, blocked, 100, "2026-01-03T00:00:00Z", "hidden");
        pin(mixed, visible, 1, "2026-01-01T00:00:00Z", "visible");
        jdbc.update("INSERT INTO member_block (blocker_id, blocked_id, source) VALUES (?, ?, 'REPORT')",
                viewer, blocked);

        var candidates = repository.findGlobal(viewer, LATITUDE, LONGITUDE,
                HotPlaceSort.POPULAR);
        var representative = pinRepository.findRepresentativePinsByPlaceIds(
                List.of(onlyBlocked, mixed), viewer);

        assertThat(candidates).extracting(candidate -> candidate.placeId())
                .containsExactly(mixed);
        assertThat(candidates.getFirst().activePinCount()).isEqualTo(1);
        assertThat(representative).containsOnlyKeys(mixed);
        assertThat(representative.get(mixed).comment()).isEqualTo("visible");
    }

    @Test
    void 대표_PIN은_좋아요_수_등록시각_ID순으로_선정한다() {
        Long viewer = member();
        Long placeId = place("대표", 10);
        pin(placeId, member(), 3, "2026-01-01T00:00:00Z", "older");
        pin(placeId, member(), 3, "2026-01-02T00:00:00Z", "winner");
        pin(placeId, member(), 1, "2026-01-03T00:00:00Z", "less liked");

        var result = pinRepository.findRepresentativePinsByPlaceIds(List.of(placeId), viewer);

        assertThat(result.get(placeId).comment()).isEqualTo("winner");
    }

    @Test
    void 신고_누적과_삭제된_장소곡은_집계와_대표_PIN에서_제외한다() {
        Long viewer = member();
        Long reportedPlace = place("신고", 10);
        Long deletedTrackPlace = place("삭제 장소곡", 20);
        pin(reportedPlace, member(), 1, "2026-01-01T00:00:00Z", "reported");
        pin(deletedTrackPlace, member(), 1, "2026-01-01T00:00:00Z", "deleted");
        jdbc.update("UPDATE pin SET report_count = 10 WHERE place_id = ?", reportedPlace);
        jdbc.update("UPDATE place_track SET deleted_at = CURRENT_TIMESTAMP WHERE place_id = ?",
                deletedTrackPlace);

        assertThat(repository.findGlobal(viewer, LATITUDE, LONGITUDE, HotPlaceSort.POPULAR))
                .isEmpty();
        assertThat(pinRepository.findRepresentativePinsByPlaceIds(
                List.of(reportedPlace, deletedTrackPlace), viewer)).isEmpty();
    }

    private Long member() {
        return jdbc.queryForObject("INSERT INTO member DEFAULT VALUES RETURNING id", Long.class);
    }

    private Long place(String name, int distanceMeters) {
        return jdbc.queryForObject("""
                INSERT INTO place (name, address, source, location,
                    administrative_region_code, sido, sigungu, eup_myeon_dong)
                VALUES (?, '주소', 'MAP_SELECTION',
                    ST_Project(ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?, radians(0)),
                    '1168010100', '서울특별시', '강남구', '역삼1동')
                RETURNING id
                """, Long.class, name, LONGITUDE, LATITUDE, distanceMeters);
    }

    private void pin(Long placeId, Long memberId, int likes, String createdAt, String comment) {
        Long trackId = jdbc.queryForObject("""
                INSERT INTO track (provider, provider_track_id, title, artist_name, album_image_url)
                VALUES ('TEST', ?, '곡', '가수', 'https://image.test/cover') RETURNING id
                """, Long.class, "hot-" + placeId + "-" + memberId);
        Long placeTrackId = jdbc.queryForObject("""
                INSERT INTO place_track (place_id, track_id) VALUES (?, ?) RETURNING id
                """, Long.class, placeId, trackId);
        jdbc.update("""
                INSERT INTO pin (member_id, place_id, place_track_id, clip_start_ms,
                    introduction, like_count, created_at)
                VALUES (?, ?, ?, 0, ?, ?, ?::timestamptz)
                """, memberId, placeId, placeTrackId, comment, likes, createdAt);
    }
}
