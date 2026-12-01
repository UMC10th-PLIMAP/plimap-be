package com.example.plimap.domain.auth.repository;

import com.example.plimap.domain.auth.entity.WithdrawnBan;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.entity.WithdrawnBanId;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WithdrawnBanRepository extends JpaRepository<WithdrawnBan, WithdrawnBanId> {

    // 14일이 지나 재가입했다가 다시 탈퇴하면 정리 전의 만료 기록이 남아 있을 수 있어 덮어쓴다.
    @Modifying
    @Query(value = """
            INSERT INTO withdrawn_ban (provider, subject_hash, reason, banned_at, expires_at)
            VALUES (:provider, :subjectHash, :reason, :bannedAt, :expiresAt)
            ON CONFLICT (provider, subject_hash)
            DO UPDATE SET reason = EXCLUDED.reason, banned_at = EXCLUDED.banned_at, expires_at = EXCLUDED.expires_at
            """, nativeQuery = true)
    void upsert(
            @Param("provider") String provider,
            @Param("subjectHash") String subjectHash,
            @Param("reason") String reason,
            @Param("bannedAt") Instant bannedAt,
            @Param("expiresAt") Instant expiresAt);

    @Query("""
            SELECT wb.expiresAt FROM WithdrawnBan wb
            WHERE wb.id.provider = :provider AND wb.id.subjectHash = :subjectHash AND wb.expiresAt > :now
            """)
    Optional<Instant> findActiveExpiresAt(
            @Param("provider") AuthProvider provider,
            @Param("subjectHash") String subjectHash,
            @Param("now") Instant now);

    @Modifying
    @Query("DELETE FROM WithdrawnBan wb WHERE wb.expiresAt <= :now")
    int deleteExpired(@Param("now") Instant now);
}
