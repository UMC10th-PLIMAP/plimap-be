package com.example.plimap.domain.track.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.place.entity.PlaceSource;
import com.example.plimap.domain.track.dto.SelectedTrackCache;
import com.example.plimap.domain.track.dto.request.TrackCommand;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.repository.SelectedTrackCacheRepository;
import com.example.plimap.domain.track.repository.TrackRepository;
import com.example.plimap.domain.track.service.command.TrackCommandService;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@Transactional
class TrackCommandServiceRedisIntegrationTest {

    private static final Long ITUNES_TRACK_ID = 987654321L;
    private static final Long ALBUM_ITUNES_TRACK_ID = 987654322L;
    private static final String KEY = "track:selection:" + ITUNES_TRACK_ID;

    @Autowired
    private TrackCommandService trackCommandService;

    @Autowired
    private SelectedTrackCacheRepository selectedTrackCacheRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TrackRepository trackRepository;

    @AfterEach
    void clearSelectionCache() {
        redisTemplate.delete(KEY);
        redisTemplate.delete("track:selection:" + ALBUM_ITUNES_TRACK_ID);
    }

    @Test
    void Redis_Reader_Bean으로_selection을_읽어_Track과_PlaceTrack을_생성한다() {
        Place place = savePlace();
        selectedTrackCacheRepository.save(selectedTrack());

        PlaceTrack result = trackCommandService.getOrCreatePlaceTrack(
                place,
                new TrackCommand.Create(ITUNES_TRACK_ID)
        );

        assertThat(result.getTrack().getProvider()).isEqualTo("YOUTUBE");
        assertThat(result.getTrack().getProviderTrackId()).isEqualTo("abcdefghijk");
        assertThat(result.getTrack().getTitle()).isEqualTo("밤편지");
        assertThat(result.getTrack().getArtistName()).isEqualTo("아이유");
        assertThat(result.getTrack().getAlbumImageUrl())
                .isEqualTo("https://image.example/cover.jpg");
        assertThat(result.getPlace().getId()).isEqualTo(place.getId());
        assertThat(trackRepository.findItunesTrackIdsByTrackId(result.getTrack().getId()))
                .containsExactly(ITUNES_TRACK_ID);
        assertThat(result.getTrack().getItunesGenre()).isEqualTo("K-Pop");
    }

    @Test
    void 다른_iTunes_곡이_같은_영상으로_한_곡이_되면_iTunes_곡_ID를_모두_연결한다() {
        // given: 싱글판과 앨범판이 같은 영상으로 선택됐다
        selectedTrackCacheRepository.save(selectedTrack());
        selectedTrackCacheRepository.save(new SelectedTrackCache(ALBUM_ITUNES_TRACK_ID, "abcdefghijk", "밤편지",
                "아이유", "Palette", null, null, 253000, "K-Pop"));

        // when
        PlaceTrack single = trackCommandService.getOrCreatePlaceTrack(savePlace(), new TrackCommand.Create(ITUNES_TRACK_ID));
        PlaceTrack album = trackCommandService.getOrCreatePlaceTrack(savePlace(),
                new TrackCommand.Create(ALBUM_ITUNES_TRACK_ID));

        // then
        assertThat(album.getTrack().getId()).isEqualTo(single.getTrack().getId());
        assertThat(trackRepository.findItunesTrackIdsByTrackId(single.getTrack().getId()))
                .containsExactly(ITUNES_TRACK_ID, ALBUM_ITUNES_TRACK_ID);
    }

    @Test
    void iTunes_정보가_없는_기존_곡은_다음_등록_때_채운다() {
        // given: 컬럼 추가 전에 만든 곡처럼 iTunes 정보 없이 저장해 둔다
        Track legacy = Track.create("YOUTUBE", "abcdefghijk", "밤편지", "아이유", null, null, null, null);
        entityManager.persist(legacy);
        entityManager.flush();
        selectedTrackCacheRepository.save(selectedTrack());

        // when
        PlaceTrack result = trackCommandService.getOrCreatePlaceTrack(savePlace(), new TrackCommand.Create(ITUNES_TRACK_ID));
        entityManager.flush();
        entityManager.clear();

        // then
        Track reloaded = entityManager.find(Track.class, result.getTrack().getId());
        assertThat(reloaded.getId()).isEqualTo(legacy.getId());
        assertThat(trackRepository.findItunesTrackIdsByTrackId(legacy.getId())).containsExactly(ITUNES_TRACK_ID);
        assertThat(reloaded.getItunesGenre()).isEqualTo("K-Pop");
    }

    @Test
    void 같은_iTunes_곡이_있으면_선택_캐시의_영상이_달라도_그_곡을_쓴다() {
        // given: 관리자가 영상을 교체해 DB 곡의 영상과 선택 캐시의 옛 영상이 다르다
        Track replaced = Track.create("YOUTUBE", "replacedVid", "밤편지", "아이유", null, null, null, null);
        entityManager.persist(replaced);
        entityManager.flush();
        trackRepository.linkItunesTrack(ITUNES_TRACK_ID, replaced.getId());
        selectedTrackCacheRepository.save(selectedTrack());

        // when
        PlaceTrack result = trackCommandService.getOrCreatePlaceTrack(savePlace(), new TrackCommand.Create(ITUNES_TRACK_ID));

        // then
        assertThat(result.getTrack().getId()).isEqualTo(replaced.getId());
        assertThat(result.getTrack().getProviderTrackId()).isEqualTo("replacedVid");
    }

    private Place savePlace() {
        Point location = new GeometryFactory(new PrecisionModel(), 4326)
                .createPoint(new Coordinate(127.0, 37.0));
        Place place = Place.builder()
                .name("테스트 장소")
                .address("서울특별시 테스트구")
                .source(PlaceSource.MAP_SELECTION)
                .location(location)
                .build();
        entityManager.persist(place);
        entityManager.flush();
        return place;
    }

    private SelectedTrackCache selectedTrack() {
        return new SelectedTrackCache(
                ITUNES_TRACK_ID,
                "abcdefghijk",
                "밤편지",
                "아이유",
                "Palette",
                "https://image.example/cover.jpg",
                "https://audio.example/preview.m4a",
                253000,
                "K-Pop"
        );
    }
}
