package com.example.plimap.domain.track.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.plimap.domain.track.dto.GenreMappingSummary;
import com.example.plimap.domain.track.dto.TrackManagementInfo;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.exception.TrackErrorCode;
import com.example.plimap.domain.track.exception.TrackException;
import com.example.plimap.domain.track.service.command.TrackManagementCommandService;
import com.example.plimap.domain.track.service.query.TrackManagementQueryService;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Set;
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
class TrackManagementIntegrationTest {

    private static final Long ADMIN_ID = 99L;

    @Autowired private TrackManagementCommandService commandService;
    @Autowired private TrackManagementQueryService queryService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;
    private int seq = 0;

    @Test
    void 배포_시_노션_부록의_iTunes_장르_기본_매핑이_들어가_있다() {
        // given
        Long hipHop = jdbc.queryForObject("SELECT id FROM genre WHERE name = '힙합/랩'", Long.class);
        Long jPop = jdbc.queryForObject("SELECT id FROM genre WHERE name = 'J-POP'", Long.class);

        // when & then
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM genre_mapping WHERE updated_by = 0", Long.class))
                .isEqualTo(25L);
        assertThat(summary("Hip-Hop/Rap").mapped()).isTrue();
        assertThat(summary("Hip-Hop/Rap").genreId()).isEqualTo(hipHop);
        assertThat(summary("Korean Hip-Hop").genreId()).isEqualTo(hipHop);
        assertThat(summary("Anime").genreId()).isEqualTo(jPop);
    }

    @Test
    void 매핑을_저장하고_덮어쓰며_매핑_안_함은_매핑_장르가_없다() {
        // given
        long genreId = firstGenreId();
        Track track = saveTrack("테스트장르A");

        // when & then: 처음 저장
        commandService.saveGenreMapping("테스트장르A", genreId, ADMIN_ID);
        assertThat(queryService.getTrackInfo(track.getId()).mappedGenreId()).isEqualTo(genreId);

        // when & then: '매핑 안 함'으로 덮어쓴다
        commandService.saveGenreMapping("테스트장르A", null, ADMIN_ID);
        assertThat(queryService.getTrackInfo(track.getId()).mappedGenreId()).isNull();
        assertThat(summary("테스트장르A")).isEqualTo(new GenreMappingSummary("테스트장르A", true, null, 1));
    }

    @Test
    void 매핑을_정하지_않은_장르와_곡이_없는_매핑도_목록에_나온다() {
        // given
        saveTrack("테스트장르B");
        saveTrack("테스트장르B");
        commandService.saveGenreMapping("테스트장르C", firstGenreId(), ADMIN_ID);

        // when
        List<GenreMappingSummary> summaries = queryService.findGenreMappingSummaries();

        // then
        assertThat(summary("테스트장르B")).isEqualTo(new GenreMappingSummary("테스트장르B", false, null, 2));
        assertThat(summary("테스트장르C").trackCount()).isZero();
        assertThat(summaries).extracting(GenreMappingSummary::trackCount).isSortedAccordingTo((a, b) -> Long.compare(b, a));
    }

    @Test
    void 곡_단위_지정이_매핑보다_우선한다() {
        // given
        List<Long> genreIds = jdbc.queryForList("SELECT id FROM genre ORDER BY id LIMIT 2", Long.class);
        Track track = saveTrack("테스트장르D");
        commandService.saveGenreMapping("테스트장르D", genreIds.get(0), ADMIN_ID);

        // when
        commandService.overrideGenre(track.getId(), genreIds.get(1));
        entityManager.flush();
        entityManager.clear();

        // then
        TrackManagementInfo info = queryService.getTrackInfo(track.getId());
        assertThat(info.genreOverrideId()).isEqualTo(genreIds.get(1));
        assertThat(info.resolvedGenreId(Set.copyOf(genreIds))).isEqualTo(genreIds.get(1));

        commandService.overrideGenre(track.getId(), null);
        entityManager.flush();
        entityManager.clear();
        assertThat(queryService.getTrackInfo(track.getId()).resolvedGenreId(Set.copyOf(genreIds)))
                .isEqualTo(genreIds.get(0));
    }

    @Test
    void 없는_곡은_조회하거나_장르를_지정할_수_없다() {
        assertThatThrownBy(() -> queryService.getTrackInfo(Long.MAX_VALUE))
                .isInstanceOfSatisfying(TrackException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(TrackErrorCode.TRACK_NOT_FOUND));
        assertThatThrownBy(() -> commandService.overrideGenre(Long.MAX_VALUE, null))
                .isInstanceOfSatisfying(TrackException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(TrackErrorCode.TRACK_NOT_FOUND));
    }

    private GenreMappingSummary summary(String itunesGenre) {
        return queryService.findGenreMappingSummaries().stream()
                .filter(s -> s.itunesGenre().equals(itunesGenre))
                .findFirst().orElseThrow();
    }

    private long firstGenreId() {
        return jdbc.queryForObject("SELECT min(id) FROM genre", Long.class);
    }

    private Track saveTrack(String itunesGenre) {
        Track track = Track.create("YOUTUBE", "genre-test-" + (seq++), "곡", "가수", null, null, null, null);
        track.recordItunesGenre(itunesGenre);
        entityManager.persist(track);
        entityManager.flush();
        return track;
    }
}
