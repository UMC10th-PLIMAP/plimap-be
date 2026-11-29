package com.example.plimap.domain.track.repository.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.track.dto.TrackMetadataCache;
import com.example.plimap.domain.track.repository.exception.CacheSerializationException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.JacksonException;

class RedisTrackMetadataCacheRepositoryTest {

    @Test
    void 기존_JSON에_장르가_없어도_메타데이터를_읽는다() {
        // given
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(KEY)).thenReturn("""
                {"itunesTrackId":123,"title":"Song","artistName":"Artist",
                 "albumTitle":"Album","albumImageUrl":null,"previewUrl":null,"durationMs":1000}
                """);
        // when
        TrackMetadataCache result = repository.findByItunesTrackId(123L).orElseThrow();
        // then
        assertThat(result.title()).isEqualTo("Song");
        assertThat(result.primaryGenreName()).isNull();
    }

    @Test
    void 장르를_포함한_메타데이터가_JSON_왕복_변환에서_유지된다() {
        // given
        TrackMetadataCache metadata = new TrackMetadataCache(
                123L, "Song", "Artist", "Album", null, null, 1000, "Electronica"
        );
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        ArgumentCaptor<String> valueCaptor = ArgumentCaptor.forClass(String.class);
        // when
        repository.save(metadata);
        // then
        verify(valueOperations).set(org.mockito.ArgumentMatchers.eq(KEY), valueCaptor.capture(),
                org.mockito.ArgumentMatchers.eq(Duration.ofHours(24)));
        assertThat(objectMapper.readValue(valueCaptor.getValue(), TrackMetadataCache.class)).isEqualTo(metadata);
        verify(valueOperations, never()).get(any());
        verify(redisTemplate, never()).execute(any(RedisScript.class), any(), any(Object[].class));
    }

    private static final String KEY = "track:metadata:123";

    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RedisTrackMetadataCacheRepository repository =
            new RedisTrackMetadataCacheRepository(redisTemplate, objectMapper);

    @Test
    void 곡_메타데이터를_iTunes_ID_키로_24시간_저장한다() {
        TrackMetadataCache metadata = new TrackMetadataCache(
                123L,
                "밤편지",
                "아이유",
                "Palette",
                "https://image.example/cover.jpg",
                "https://audio.example/preview.m4a",
                253000
        );
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of(KEY)), any(Object[].class)))
                .thenReturn(1L);
        ArgumentCaptor<String> valueCaptor = ArgumentCaptor.forClass(String.class);

        repository.save(metadata);

        verify(redisTemplate).execute(
                any(RedisScript.class), eq(List.of(KEY)), eq("0"), eq(""),
                valueCaptor.capture(),
                eq(Long.toString(Duration.ofHours(24).toMillis()))
        );
        TrackMetadataCache stored =
                objectMapper.readValue(valueCaptor.getValue(), TrackMetadataCache.class);
        assertThat(stored).isEqualTo(metadata);
    }

    @ParameterizedTest
    @MethodSource("redisFailures")
    void 장르_보존_조회와_CAS의_Redis_장애를_충돌로_처리하지_않는다(
            DataAccessException failure, boolean onRead
    ) {
        // given
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        if (onRead) {
            when(valueOperations.get(KEY)).thenThrow(failure);
        } else {
            when(redisTemplate.execute(any(RedisScript.class), eq(List.of(KEY)), any(Object[].class)))
                    .thenThrow(failure);
        }
        // when, then
        assertThatThrownBy(() -> repository.save(metadata())).isSameAs(failure);
        verify(valueOperations).get(KEY);
        if (onRead) {
            verify(redisTemplate, never()).execute(any(RedisScript.class), any(), any(Object[].class));
        } else {
            verify(redisTemplate).execute(any(RedisScript.class), eq(List.of(KEY)), any(Object[].class));
        }
    }

    static Stream<Arguments> redisFailures() {
        return Stream.of(
                Arguments.of(new RedisConnectionFailureException("redis unavailable"), true),
                Arguments.of(new RedisConnectionFailureException("redis unavailable"), false),
                Arguments.of(new QueryTimeoutException("redis timeout"), true),
                Arguments.of(new QueryTimeoutException("redis timeout"), false)
        );
    }

    @Test
    void 기존_메타데이터_JSON이_손상되면_CAS로_덮어쓰지_않고_오류를_전달한다() {
        // given
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(KEY)).thenReturn("invalid-json");
        // when, then
        assertThatThrownBy(() -> repository.save(metadata())).isInstanceOf(CacheSerializationException.class);
        verify(redisTemplate, never()).execute(any(RedisScript.class), any(), any(Object[].class));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {2L})
    void 유효하지_않은_CAS_응답은_충돌로_처리하지_않는다(Long result) {
        // given
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of(KEY)), any(Object[].class)))
                .thenReturn(result);
        // when, then
        assertThatThrownBy(() -> repository.save(metadata()))
                .isInstanceOf(InvalidDataAccessApiUsageException.class);
        verify(valueOperations).get(KEY);
        verify(redisTemplate).execute(any(RedisScript.class), eq(List.of(KEY)), any(Object[].class));
    }

    @Test
    void iTunes_ID로_곡_메타데이터를_조회한다() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(KEY)).thenReturn(objectMapper.writeValueAsString(metadata()));

        Optional<TrackMetadataCache> result = repository.findByItunesTrackId(123L);

        assertThat(result).contains(metadata());
    }

    @Test
    void 곡_메타데이터가_없으면_empty를_반환한다() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(KEY)).thenReturn(null);

        assertThat(repository.findByItunesTrackId(123L)).isEmpty();
    }

    @Test
    void 메타데이터_역직렬화_오류를_DataAccessException으로_변환한다() {
        ObjectMapper failingObjectMapper = mock(ObjectMapper.class);
        JacksonException jacksonException = mock(JacksonException.class);
        RedisTrackMetadataCacheRepository failingRepository =
                new RedisTrackMetadataCacheRepository(redisTemplate, failingObjectMapper);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(KEY)).thenReturn("invalid-json");
        when(failingObjectMapper.readValue("invalid-json", TrackMetadataCache.class))
                .thenThrow(jacksonException);

        assertThatThrownBy(() -> failingRepository.findByItunesTrackId(123L))
                .isInstanceOf(CacheSerializationException.class)
                .hasCause(jacksonException);
    }

    @Test
    void 메타데이터_직렬화_오류를_DataAccessException으로_변환한다() {
        ObjectMapper failingObjectMapper = mock(ObjectMapper.class);
        JacksonException jacksonException = mock(JacksonException.class);
        RedisTrackMetadataCacheRepository failingRepository =
                new RedisTrackMetadataCacheRepository(redisTemplate, failingObjectMapper);
        when(failingObjectMapper.writeValueAsString(any(TrackMetadataCache.class)))
                .thenThrow(jacksonException);

        assertThatThrownBy(() -> failingRepository.save(metadata()))
                .isInstanceOf(CacheSerializationException.class)
                .hasCause(jacksonException);
    }

    private TrackMetadataCache metadata() {
        return new TrackMetadataCache(
                123L,
                "밤편지",
                "아이유",
                "Palette",
                "https://image.example/cover.jpg",
                "https://audio.example/preview.m4a",
                253000
        );
    }
}
