package com.example.plimap.domain.notification.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class FcmSessionRepository {

    private final JdbcTemplate jdbc;

    public void insert(UUID id, Long memberId, Instant expiresAt) {
        jdbc.update("INSERT INTO fcm_session (id, member_id, expires_at) VALUES (?, ?, ?)",
                id, memberId, expiresAt.atOffset(ZoneOffset.UTC));
    }

    public Optional<State> lock(UUID id, Long memberId) {
        return jdbc.query("""
                SELECT expires_at, revoked_at FROM fcm_session
                WHERE id = ? AND member_id = ? FOR UPDATE
                """, (row, index) -> new State(
                row.getObject("expires_at", OffsetDateTime.class).toInstant(),
                row.getObject("revoked_at", OffsetDateTime.class) != null), id, memberId).stream().findFirst();
    }

    public void extend(UUID id, Instant expiresAt) {
        jdbc.update("UPDATE fcm_session SET expires_at = greatest(expires_at, ?) WHERE id = ?",
                expiresAt.atOffset(ZoneOffset.UTC), id);
    }

    public void revoke(UUID id) {
        jdbc.update("UPDATE fcm_session SET revoked_at = CURRENT_TIMESTAMP WHERE id = ? AND revoked_at IS NULL", id);
    }

    public void registerToken(Long memberId, UUID sessionId, String token, UUID version) {
        jdbc.update("""
                INSERT INTO device_token (member_id, token, fcm_session_id, registration_version)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (fcm_session_id) DO UPDATE
                SET token = EXCLUDED.token, registration_version = EXCLUDED.registration_version,
                    updated_at = CURRENT_TIMESTAMP
                """, memberId, token, sessionId, version);
    }

    public void releaseInactiveToken(String token) {
        // A concurrent refresh can hold this row. Skip it and let the unique constraint decide.
        jdbc.update("""
                WITH inactive AS (
                    SELECT s.id FROM fcm_session s
                    JOIN device_token d ON d.fcm_session_id = s.id
                    WHERE d.token = ? AND (s.revoked_at IS NOT NULL OR s.expires_at <= clock_timestamp())
                    FOR UPDATE OF s SKIP LOCKED
                )
                DELETE FROM device_token d USING inactive
                WHERE d.fcm_session_id = inactive.id AND d.token = ?
                """, token, token);
    }

    public boolean deleteRegistration(UUID sessionId, String token, UUID version) {
        return jdbc.update("""
                DELETE FROM device_token
                WHERE fcm_session_id = ? AND token = ? AND registration_version = ?
                """, sessionId, token, version) > 0;
    }

    public void deleteExpired() {
        jdbc.update("""
                DELETE FROM fcm_session WHERE id IN (
                    SELECT id FROM fcm_session WHERE expires_at <= CURRENT_TIMESTAMP
                    ORDER BY expires_at, id LIMIT 500 FOR UPDATE SKIP LOCKED
                )
                """);
    }

    public record State(Instant expiresAt, boolean revoked) {
        public boolean isActive() {
            return !revoked && expiresAt.isAfter(Instant.now());
        }
    }
}
