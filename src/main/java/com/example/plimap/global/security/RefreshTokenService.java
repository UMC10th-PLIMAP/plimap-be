package com.example.plimap.global.security;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final String KEY_PREFIX = "refresh:token:";
    private static final DefaultRedisScript<Long> ROTATE_SCRIPT = new DefaultRedisScript<>("""
            local current = redis.call('GET', KEYS[1])
            if current ~= ARGV[1] and current ~= ARGV[4] then
                return 0
            end
            local next = ARGV[2]
            if ARGV[5] == 'false' and current == ARGV[4] then
                next = ARGV[6]
            end
            redis.call('SET', KEYS[1], next, 'PX', ARGV[3])
            return 1
            """, Long.class);
    private static final DefaultRedisScript<Long> DELETE_SESSION_SCRIPT = new DefaultRedisScript<>("""
            local current = redis.call('GET', KEYS[1])
            if current and string.sub(current, 1, string.len(ARGV[1])) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);
    private static final DefaultRedisScript<Long> DELETE_LEGACY_SCRIPT = new DefaultRedisScript<>("""
            local current = redis.call('GET', KEYS[1])
            if current and not string.find(current, ':', 1, true) then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    public void save(Long memberId, String refreshTokenJti, Duration ttl) {
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }
        redisTemplate.opsForValue().set(KEY_PREFIX + memberId, refreshTokenJti, ttl);
    }

    public boolean rotateIfMatches(
            Long memberId,
            String currentRefreshTokenJti,
            String newRefreshTokenJti,
            Duration ttl
    ) {
        return rotateIfMatches(memberId, currentRefreshTokenJti, newRefreshTokenJti, ttl, null);
    }

    public void save(Long memberId, String jti, Duration ttl, UUID sessionId) {
        save(memberId, sessionValue(sessionId, jti), ttl);
    }

    public boolean rotateIfMatches(Long memberId, String currentRefreshTokenJti,
                                   String newRefreshTokenJti, Duration ttl, UUID sessionId) {
        return rotateIfMatches(memberId, currentRefreshTokenJti, newRefreshTokenJti, ttl, sessionId, true);
    }

    public boolean rotateIfMatches(Long memberId, String currentRefreshTokenJti,
                                   String newRefreshTokenJti, Duration ttl, UUID sessionId, boolean upgradeFormat) {
        if (ttl.isNegative() || ttl.isZero()) {
            return false;
        }

        Long result = redisTemplate.execute(
                ROTATE_SCRIPT,
                List.of(KEY_PREFIX + memberId),
                sessionValue(sessionId, currentRefreshTokenJti),
                sessionValue(sessionId, newRefreshTokenJti),
                String.valueOf(ttl.toMillis()),
                currentRefreshTokenJti,
                Boolean.toString(upgradeFormat),
                newRefreshTokenJti
        );
        return Long.valueOf(1L).equals(result);
    }

    public boolean matches(Long memberId, String jti, UUID sessionId) {
        String current = redisTemplate.opsForValue().get(KEY_PREFIX + memberId);
        return jti.equals(current) || sessionValue(sessionId, jti).equals(current);
    }

    public void deleteSession(Long memberId, UUID sessionId) {
        redisTemplate.execute(DELETE_SESSION_SCRIPT, List.of(KEY_PREFIX + memberId), sessionId + ":");
    }

    private String sessionValue(UUID sessionId, String jti) {
        return sessionId == null ? jti : sessionId + ":" + jti;
    }

    public void delete(Long memberId) {
        redisTemplate.execute(DELETE_LEGACY_SCRIPT, List.of(KEY_PREFIX + memberId));
    }
}
