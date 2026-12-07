package com.example.plimap.domain.home.entity;

import com.example.plimap.domain.track.entity.Track;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 주간 랭킹 제외 곡(ADM-06). 조회 전용 매핑이며, 추가·삭제는 RankingExcludedTrackRepository의 전용 쿼리로만 한다.
// 수정하지 않아 BaseEntity 대신 등록 시각만 둔다.
@Getter
@Entity
@Table(name = "ranking_excluded_track")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RankingExcludedTrack {

    @Id
    @Column(name = "track_id")
    private Long trackId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "track_id", insertable = false, updatable = false)
    private Track track;

    @Column(name = "admin_id", nullable = false, updatable = false)
    private Long adminId;

    @Column(name = "reason", length = 200, updatable = false)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
