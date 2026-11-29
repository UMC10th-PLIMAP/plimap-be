package com.example.plimap.domain.track.repository.impl;

import com.example.plimap.domain.track.dto.TrackMetadataCache;
import com.example.plimap.domain.track.repository.TrackMetadataCacheRepository;
import com.example.plimap.domain.track.repository.exception.CacheSerializationException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.JacksonException;

@Repository
@Slf4j
@RequiredArgsConstructor
public class RedisTrackMetadataCacheRepository implements TrackMetadataCacheRepository {

    static final Duration TTL = Duration.ofHours(24);
    private static final String KEY_PREFIX = "track:metadata:";
    private static final int MAX_CAS_ATTEMPTS = 3;
    private static final DefaultRedisScript<Long> SAVE_IF_UNCHANGED = new DefaultRedisScript<>("""
            local current = redis.call('GET', KEYS[1])
            if ARGV[1] == '0' then
                if current then
                    return 0
                end
            elseif current ~= ARGV[2] then
                return 0
            end
            redis.call('SET', KEYS[1], ARGV[3], 'PX', ARGV[4])
            return 1
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public Optional<TrackMetadataCache> findByItunesTrackId(Long itunesTrackId) {
        String value = redisTemplate.opsForValue().get(KEY_PREFIX + itunesTrackId);
        if (value == null) {
            return Optional.empty();
        }
        return Optional.of(deserialize(value));
    }

    private TrackMetadataCache deserialize(String value) {
        try {
            return objectMapper.readValue(value, TrackMetadataCache.class);
        } catch (JacksonException exception) {
            throw new CacheSerializationException(
                    "트랙 메타데이터 캐시 역직렬화에 실패했습니다.",
                    exception
            );
        }
    }

    @Override
    public void save(TrackMetadataCache metadata) {
        String key = KEY_PREFIX + metadata.itunesTrackId();
        String value = serialize(metadata);
        if (hasGenre(metadata)) {
            redisTemplate.opsForValue().set(key, value, TTL);
            return;
        }
        for (int attempt = 0; attempt < MAX_CAS_ATTEMPTS; attempt++) {
            String previous = redisTemplate.opsForValue().get(key);
            TrackMetadataCache merged = preserveGenre(metadata, previous);
            String mergedValue = merged == metadata ? value : serialize(merged);
            Long result = redisTemplate.execute(
                    SAVE_IF_UNCHANGED, List.of(key), previous == null ? "0" : "1",
                    previous == null ? "" : previous, mergedValue, Long.toString(TTL.toMillis())
            );
            if (Long.valueOf(1).equals(result)) {
                return;
            }
            if (!Long.valueOf(0).equals(result)) {
                throw new InvalidDataAccessApiUsageException("메타데이터 CAS 저장 결과가 유효하지 않습니다.");
            }
        }
        log.warn("트랙 메타데이터 CAS 충돌이 {}회 발생하여 저장을 생략합니다. itunesTrackId={}",
                MAX_CAS_ATTEMPTS, metadata.itunesTrackId());
    }

    private TrackMetadataCache preserveGenre(TrackMetadataCache metadata, String previous) {
        if (previous == null) {
            return metadata;
        }
        TrackMetadataCache existing = deserialize(previous);
        if (!hasGenre(existing)) {
            return metadata;
        }
        return new TrackMetadataCache(
                metadata.itunesTrackId(), metadata.title(), metadata.artistName(), metadata.albumTitle(),
                metadata.albumImageUrl(), metadata.previewUrl(), metadata.durationMs(), existing.primaryGenreName()
        );
    }

    private boolean hasGenre(TrackMetadataCache metadata) {
        return metadata.primaryGenreName() != null && !metadata.primaryGenreName().isBlank();
    }

    private String serialize(TrackMetadataCache metadata) {
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (JacksonException exception) {
            throw new CacheSerializationException("트랙 메타데이터 캐시 직렬화에 실패했습니다.", exception);
        }
    }
}
