package com.example.plimap.domain.auth.entity;

import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 탈퇴 후 재가입 제한 기록. 저장은 WithdrawnBanRepository.upsert(네이티브)로만 하고, 이 엔티티는 조회·스키마 검증용이다.
@Getter
@Entity
@Table(name = "withdrawn_ban")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WithdrawnBan {

    @EmbeddedId
    private WithdrawnBanId id;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 20)
    private WithdrawnBanReason reason;

    @Column(name = "banned_at", nullable = false)
    private Instant bannedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
}
