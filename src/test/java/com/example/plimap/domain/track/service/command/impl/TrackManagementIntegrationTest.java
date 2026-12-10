package com.example.plimap.domain.track.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.plimap.domain.track.dto.GenreMappingSummary;
import com.example.plimap.domain.track.dto.PlaybackFailureCache;
import com.example.plimap.domain.track.dto.SelectedTrackCache;
import com.example.plimap.domain.track.dto.TrackManagementInfo;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.enums.YoutubePlaybackFailureType;
import com.example.plimap.domain.track.exception.TrackErrorCode;
import com.example.plimap.domain.track.exception.TrackException;
import com.example.plimap.domain.track.repository.PlaybackFailureCacheRepository;
import com.example.plimap.domain.track.repository.SelectedTrackCacheRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;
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
    @Autowired private PlaybackFailureCacheRepository playbackFailureCacheRepository;
    @Autowired private SelectedTrackCacheRepository selectedTrackCacheRepository;
    @Autowired private TrackRepository trackRepository;
    @Autowired private StringRedisTemplate redisTemplate;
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

    @Test
    void 영상을_교체하면_커밋_후_재생_실패_캐시를_지우고_선택_캐시는_남긴다() {
        // given
        Track track = saveTrack("테스트장르E");
        Long itunesTrackId = linkItunes(track);
        playbackFailureCacheRepository.save(PlaybackFailureCache.create(
                itunesTrackId, track.getProviderTrackId(), 101, YoutubePlaybackFailureType.EMBED_BLOCKED));
        selectedTrackCacheRepository.save(new SelectedTrackCache(
                itunesTrackId, track.getProviderTrackId(), "곡", "가수", null, null, null, 1000));
        assertThat(queryService.getTrackInfo(track.getId()).playbackFailureCached()).isTrue();

        // when
        String previous = commandService.changeYoutubeVideo(track.getId(), "newVideo_01");

        // then: 커밋 전에는 지우지 않는다
        assertThat(previous).isEqualTo(track.getProviderTrackId());
        assertThat(playbackFailureCacheRepository.findByItunesTrackId(itunesTrackId)).isPresent();
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            TrackManagementInfo info = queryService.getTrackInfo(track.getId());
            assertThat(info.youtubeVideoId()).isEqualTo("newVideo_01");
            assertThat(info.itunesTrackIds()).containsExactly(itunesTrackId);
            assertThat(playbackFailureCacheRepository.findByItunesTrackId(itunesTrackId)).isEmpty();
            // 곡을 고른 뒤 핀 등록 전인 사용자를 위해 선택 캐시는 남긴다(재생 준비가 지금 영상으로 바꾼다).
            assertThat(selectedTrackCacheRepository.findByItunesTrackId(itunesTrackId)).isPresent();
        } finally {
            trackRepository.deleteById(track.getId());
            redisTemplate.delete("track:selection:" + itunesTrackId);
        }
    }

    @Test
    void 영상_교체_커밋_뒤에_저장된_새_영상의_재생_실패는_지우지_않는다() {
        // given
        Track track = saveTrack("테스트장르I");
        Long itunesTrackId = linkItunes(track);
        commandService.changeYoutubeVideo(track.getId(), "newVideo_02");
        // 커밋과 커밋 후 삭제 사이에 새 영상의 실패가 먼저 저장된 경우
        playbackFailureCacheRepository.save(PlaybackFailureCache.create(
                itunesTrackId, "newVideo_02", 101, YoutubePlaybackFailureType.EMBED_BLOCKED));

        // when
        TestTransaction.flagForCommit();
        TestTransaction.end();

        // then
        try {
            assertThat(playbackFailureCacheRepository.findByItunesTrackId(itunesTrackId))
                    .hasValueSatisfying(failure -> assertThat(failure.youtubeVideoId()).isEqualTo("newVideo_02"));
        } finally {
            playbackFailureCacheRepository.deleteByItunesTrackId(itunesTrackId);
            trackRepository.deleteById(track.getId());
        }
    }

    @Test
    void 지금_영상이_아닌_재생_실패는_곡_상세에서_재생_실패로_보지_않는다() {
        // given
        Track track = saveTrack("테스트장르H");
        Long itunesTrackId = linkItunes(track);
        playbackFailureCacheRepository.save(PlaybackFailureCache.create(
                itunesTrackId, "oldVideo_01", 101, YoutubePlaybackFailureType.EMBED_BLOCKED));

        // when & then
        assertThat(queryService.getTrackInfo(track.getId()).playbackFailureCached()).isFalse();
        playbackFailureCacheRepository.deleteByItunesTrackId(itunesTrackId);
    }

    @Test
    void 다른_곡이_쓰는_영상으로는_교체할_수_없다() {
        // given
        Track track = saveTrack("테스트장르F");
        Track other = saveTrack("테스트장르F");

        // when & then
        assertThatThrownBy(() -> commandService.changeYoutubeVideo(track.getId(), other.getProviderTrackId()))
                .isInstanceOfSatisfying(TrackException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(TrackErrorCode.YOUTUBE_VIDEO_ALREADY_USED));
    }

    @Test
    void 재생_실패_캐시_초기화는_연결된_모든_iTunes_곡의_캐시를_커밋_후에_지운다() {
        // given: 싱글판·앨범판 두 iTunes 곡이 한 곡에 연결돼 있다
        Track track = saveTrack("테스트장르G");
        Long single = linkItunes(track);
        Long album = linkItunes(track);
        playbackFailureCacheRepository.save(PlaybackFailureCache.create(
                album, track.getProviderTrackId(), 100, YoutubePlaybackFailureType.VIDEO_UNAVAILABLE));

        // when
        boolean cleared = commandService.clearPlaybackFailure(track.getId());

        // then
        assertThat(cleared).isTrue();
        assertThat(playbackFailureCacheRepository.findByItunesTrackId(album)).isPresent();
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            assertThat(playbackFailureCacheRepository.findByItunesTrackId(album)).isEmpty();
            assertThat(commandService.clearPlaybackFailure(track.getId())).isFalse();
            assertThat(trackRepository.findItunesTrackIdsByTrackId(track.getId())).containsExactly(single, album);
        } finally {
            trackRepository.deleteById(track.getId());
        }
    }

    // Redis는 롤백되지 않아 다른 실행과 키가 겹치지 않게 큰 임의 값을 쓴다.
    private Long linkItunes(Track track) {
        long itunesTrackId = System.nanoTime();
        trackRepository.linkItunesTrack(itunesTrackId, track.getId());
        return itunesTrackId;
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
        Track track = Track.create("YOUTUBE", "genre-test-" + System.nanoTime() + "-" + (seq++), "곡", "가수",
                null, null, null, null);
        track.recordItunesGenre(itunesGenre);
        entityManager.persist(track);
        entityManager.flush();
        return track;
    }
}
