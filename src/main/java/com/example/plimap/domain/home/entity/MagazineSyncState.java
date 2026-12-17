package com.example.plimap.domain.home.entity;

import com.example.plimap.domain.home.enums.MagazineSyncStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 마지막 매거진 동기화 결과. Migration이 넣은 id = 1 행 하나만 고친다.
// 시도 결과만 덮어쓰는 행이라 BaseEntity 대신 동기화 시각만 둔다.
@Getter
@Entity
@Table(name = "magazine_sync_state")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MagazineSyncState {

    public static final short SINGLE_ROW_ID = 1;
    private static final int MAX_ERROR_LENGTH = 500;

    @Id
    @Column(name = "id")
    private Short id;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_status", length = 20)
    private MagazineSyncStatus lastStatus;

    @Column(name = "last_error", length = MAX_ERROR_LENGTH)
    private String lastError;

    public void recordSuccess(Instant syncedAt) {
        this.lastSyncedAt = syncedAt;
        this.lastStatus = MagazineSyncStatus.SUCCESS;
        this.lastError = null;
    }

    public void recordFailure(Instant syncedAt, String error) {
        this.lastSyncedAt = syncedAt;
        this.lastStatus = MagazineSyncStatus.FAILED;
        this.lastError = error == null || error.length() <= MAX_ERROR_LENGTH
                ? error : error.substring(0, MAX_ERROR_LENGTH);
    }
}
