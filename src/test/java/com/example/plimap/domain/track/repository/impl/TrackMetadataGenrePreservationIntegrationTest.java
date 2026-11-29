package com.example.plimap.domain.track.repository.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.plimap.domain.track.dto.TrackMetadataCache;
import com.example.plimap.domain.track.dto.TrackSearchCache;
import com.example.plimap.domain.track.dto.request.TrackRequest;
import com.example.plimap.domain.track.repository.PlaybackFailureCacheRepository;
import com.example.plimap.domain.track.repository.TrackMetadataCacheRepository;
import com.example.plimap.domain.track.repository.TrackSearchCacheRepository;
import com.example.plimap.domain.track.service.query.impl.TrackQueryServiceImpl;
import com.example.plimap.global.external.itunes.ItunesSearchClient;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
@ExtendWith(OutputCaptureExtension.class)
class TrackMetadataGenrePreservationIntegrationTest {

    private static final long TRACK_ID = 987654321L;
    private static final String METADATA_KEY = "track:metadata:" + TRACK_ID;
    private static final String SEARCH_KEY = "track:search:v3:genre-review:20";
    private static final String NEXT_METADATA_KEY = "track:metadata:" + (TRACK_ID + 1);

    @Autowired
    private TrackMetadataCacheRepository metadataRepository;

    @Autowired
    private TrackSearchCacheRepository searchRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @BeforeEach
    void setUp() {
        redisTemplate.delete(List.of(METADATA_KEY, SEARCH_KEY, NEXT_METADATA_KEY));
    }

    @Test
    void 장르_필드가_없는_검색_캐시_적중시_기존_메타데이터의_장르를_보존한다() {
        // given
        metadataRepository.save(metadata("Original", "Pop"));
        redisTemplate.opsForValue().set(SEARCH_KEY, """
                {"tracks":[{"itunesTrackId":987654321,"title":"Cached Song","artistName":"Artist",
                 "albumTitle":"Album","albumImageUrl":null,"previewUrl":null,"durationMs":1000}]}
                """, Duration.ofHours(24));
        ItunesSearchClient itunesClient = mock(ItunesSearchClient.class);
        TrackQueryServiceImpl service = new TrackQueryServiceImpl(
                itunesClient, metadataRepository, searchRepository, mock(PlaybackFailureCacheRepository.class)
        );
        // when
        var result = service.searchTracks(new TrackRequest.Search("genre-review", 20));
        TrackMetadataCache stored = metadataRepository.findByItunesTrackId(TRACK_ID).orElseThrow();
        // then
        verifyNoInteractions(itunesClient);
        assertThat(result.tracks().getFirst().trackName()).isEqualTo("Cached Song");
        assertThat(stored.title()).isEqualTo("Cached Song");
        assertThat(stored.primaryGenreName()).isEqualTo("Pop");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void 새_장르가_없으면_기존_장르만_보존하고_다른_필드와_TTL은_갱신한다(String genre) {
        // given
        metadataRepository.save(metadata("Original", "Pop"));
        redisTemplate.expire(METADATA_KEY, Duration.ofMinutes(1));
        TrackMetadataCache incoming = new TrackMetadataCache(
                TRACK_ID, "Updated", "New Artist", "New Album", "https://image.example/new.jpg",
                "https://audio.example/new.m4a", 2000, genre
        );
        // when
        metadataRepository.save(incoming);
        // then
        TrackMetadataCache stored = metadataRepository.findByItunesTrackId(TRACK_ID).orElseThrow();
        assertThat(stored).isEqualTo(new TrackMetadataCache(
                TRACK_ID, incoming.title(), incoming.artistName(), incoming.albumTitle(),
                incoming.albumImageUrl(), incoming.previewUrl(), incoming.durationMs(), "Pop"
        ));
        assertThat(redisTemplate.getExpire(METADATA_KEY)).isBetween(86390L, 86400L);
        assertThat(stored.primaryGenreName()).isEqualTo("Pop");
    }

    @Test
    void 새_유효한_장르가_기존_장르보다_우선한다() {
        // given
        metadataRepository.save(metadata("Original", "Pop"));
        redisTemplate.expire(METADATA_KEY, Duration.ofMinutes(1));
        TrackMetadataCache updated = metadata("Updated", "Rock");
        // when
        metadataRepository.save(updated);
        // then
        assertThat(metadataRepository.findByItunesTrackId(TRACK_ID)).contains(updated);
        assertThat(redisTemplate.getExpire(METADATA_KEY)).isBetween(86390L, 86400L);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\u2003"})
    void 기존_장르도_없으면_새_메타데이터를_그대로_저장한다(String genre) {
        // given
        metadataRepository.save(metadata("Original", genre));
        TrackMetadataCache updated = metadata("Updated", genre);
        // when
        metadataRepository.save(updated);
        // then
        assertThat(metadataRepository.findByItunesTrackId(TRACK_ID)).contains(updated);
    }

    @Test
    void 기존_메타데이터가_없으면_장르_없는_신규_값을_24시간_저장한다() {
        // given
        TrackMetadataCache incoming = metadata("New", null);
        // when
        metadataRepository.save(incoming);
        // then
        assertThat(metadataRepository.findByItunesTrackId(TRACK_ID)).contains(incoming);
        assertThat(redisTemplate.getExpire(METADATA_KEY)).isBetween(86390L, 86400L);
    }

    @Test
    void 장르_필드가_없는_기존_메타데이터_JSON도_CAS로_갱신한다() {
        // given
        redisTemplate.opsForValue().set(METADATA_KEY, """
                {"itunesTrackId":987654321,"title":"Old","artistName":"Artist",
                 "albumTitle":"Album","albumImageUrl":null,"previewUrl":null,"durationMs":1000}
                """, Duration.ofMinutes(1));
        TrackMetadataCache incoming = metadata("Updated", null);
        // when
        metadataRepository.save(incoming);
        // then
        assertThat(metadataRepository.findByItunesTrackId(TRACK_ID)).contains(incoming);
        assertThat(redisTemplate.getExpire(METADATA_KEY)).isBetween(86390L, 86400L);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void 동시_요청이_장르를_저장하면_CAS를_재시도하여_최신_장르를_보존한다(boolean existing) {
        // given
        if (existing) {
            metadataRepository.save(metadata("Original", "Pop"));
        }
        AtomicInteger attempts = new AtomicInteger();
        try (var executor = Executors.newSingleThreadExecutor()) {
            RedisTrackMetadataCacheRepository repository = interleavingRepository(attempts, attempt -> {
                if (attempt == 1) {
                    CompletableFuture.runAsync(() -> metadataRepository.save(metadata("Concurrent", "Rock")),
                            executor).orTimeout(5, TimeUnit.SECONDS).join();
                }
            });
            // when
            repository.save(metadata("Updated", null));
        }
        // then
        assertThat(attempts.get()).isEqualTo(2);
        assertThat(metadataRepository.findByItunesTrackId(TRACK_ID)).contains(metadata("Updated", "Rock"));
        assertThat(redisTemplate.getExpire(METADATA_KEY)).isBetween(86390L, 86400L);
    }

    @Test
    void 두번_충돌한_후_세번째_CAS에서_저장에_성공한다() {
        // given
        metadataRepository.save(metadata("Original", "Pop"));
        AtomicInteger attempts = new AtomicInteger();
        RedisTrackMetadataCacheRepository repository = interleavingRepository(attempts, attempt -> {
            if (attempt < 3) {
                metadataRepository.save(metadata("Concurrent", "Genre " + attempt));
            }
        });
        // when
        repository.save(metadata("Updated", ""));
        // then
        assertThat(attempts.get()).isEqualTo(3);
        assertThat(metadataRepository.findByItunesTrackId(TRACK_ID)).contains(metadata("Updated", "Genre 2"));
    }

    @Test
    void 조회_이후_키가_만료되면_재조회하여_만료된_장르를_복원하지_않는다() {
        // given
        metadataRepository.save(metadata("Original", "Pop"));
        AtomicInteger attempts = new AtomicInteger();
        RedisTrackMetadataCacheRepository repository = interleavingRepository(attempts, attempt -> {
            if (attempt == 1) {
                redisTemplate.expire(METADATA_KEY, Duration.ZERO);
                assertThat(redisTemplate.hasKey(METADATA_KEY)).isFalse();
            }
        });
        TrackMetadataCache incoming = metadata("Updated", null);
        // when
        repository.save(incoming);
        // then
        assertThat(attempts.get()).isEqualTo(2);
        assertThat(metadataRepository.findByItunesTrackId(TRACK_ID)).contains(incoming);
        assertThat(redisTemplate.getExpire(METADATA_KEY)).isBetween(86390L, 86400L);
    }

    @Test
    void 세번_충돌하면_기존_값과_TTL을_유지하고_경고_후_검색과_다음_곡_저장을_계속한다(
            CapturedOutput output
    ) {
        // given
        metadataRepository.save(metadata("Original", "Pop"));
        TrackMetadataCache next = new TrackMetadataCache(
                TRACK_ID + 1, "Next", "Artist", "Album", null, null, 1000, null
        );
        TrackSearchCache cache = new TrackSearchCache(List.of(metadata("Updated", null), next));
        searchRepository.save("genre-review", 20, cache);
        AtomicInteger attempts = new AtomicInteger();
        RedisTrackMetadataCacheRepository repository = interleavingRepository(attempts, attempt -> {
            metadataRepository.save(metadata("Concurrent " + attempt, "Genre " + attempt));
            redisTemplate.expire(METADATA_KEY, Duration.ofMinutes(1));
        });
        ItunesSearchClient itunesClient = mock(ItunesSearchClient.class);
        TrackQueryServiceImpl service = new TrackQueryServiceImpl(
                itunesClient, repository, searchRepository, mock(PlaybackFailureCacheRepository.class)
        );
        // when
        var result = service.searchTracks(new TrackRequest.Search("genre-review", 20));
        // then
        assertThat(attempts.get()).isEqualTo(3);
        assertThat(result).isEqualTo(cache.toResponse());
        assertThat(metadataRepository.findByItunesTrackId(TRACK_ID))
                .contains(metadata("Concurrent 3", "Genre 3"));
        assertThat(redisTemplate.getExpire(METADATA_KEY)).isBetween(1L, 60L);
        assertThat(metadataRepository.findByItunesTrackId(TRACK_ID + 1)).contains(next);
        assertThat(output.getAll()).contains("CAS 충돌이 3회 발생하여 저장을 생략합니다.");
        verifyNoInteractions(itunesClient);
    }

    private RedisTrackMetadataCacheRepository interleavingRepository(
            AtomicInteger attempts, IntConsumer beforeCas
    ) {
        StringRedisTemplate template = spy(redisTemplate);
        doAnswer(invocation -> {
            beforeCas.accept(attempts.incrementAndGet());
            return invocation.callRealMethod();
        }).when(template).execute(any(RedisScript.class), eq(List.of(METADATA_KEY)), any(Object[].class));
        return new RedisTrackMetadataCacheRepository(template, new ObjectMapper());
    }

    private TrackMetadataCache metadata(String title, String genre) {
        return new TrackMetadataCache(TRACK_ID, title, "Artist", "Album", null, null, 1000, genre);
    }
}
