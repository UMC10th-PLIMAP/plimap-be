package com.example.plimap.domain.todaysong.entity;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.todaysong.enums.MoodEmoji;
import com.example.plimap.domain.todaysong.enums.TodaySongStatus;
import com.example.plimap.domain.todaysong.enums.MoodSelectionSource;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "today_song")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TodaySong extends BaseEntity {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "track_id", nullable = false)
    private Track track;

    @Column(name = "itunes_track_id", nullable = false)
    private Long itunesTrackId;

    @Column(name = "clip_start_ms", nullable = false)
    private int clipStartMs;

    @Enumerated(EnumType.STRING)
    @Column(name = "mood_emoji_id", nullable = false, length = 32)
    private MoodEmoji moodEmoji;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private TodaySongStatus status;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "selected_via", length = 6)
    private MoodSelectionSource selectedVia;

    @Column(name = "search_keyword", length = 20)
    private String searchKeyword;

    @Builder
    private TodaySong(
            Member member, Track track, Long itunesTrackId, int clipStartMs, MoodEmoji moodEmoji,
            MoodSelectionSource selectedVia, String searchKeyword
    ) {
        this.member = member;
        this.track = track;
        this.itunesTrackId = itunesTrackId;
        this.clipStartMs = clipStartMs;
        this.moodEmoji = moodEmoji;
        this.selectedVia = selectedVia;
        this.searchKeyword = searchKeyword;
        this.status = TodaySongStatus.ACTIVE;
    }

    public static TodaySong create(Member member, Track track, Long itunesTrackId, int clipStartMs, MoodEmoji moodEmoji) {
        return create(member, track, itunesTrackId, clipStartMs, moodEmoji, null, null);
    }

    public static TodaySong create(
            Member member, Track track, Long itunesTrackId, int clipStartMs, MoodEmoji moodEmoji,
            MoodSelectionSource selectedVia, String searchKeyword
    ) {
        return TodaySong.builder()
                .member(member)
                .track(track)
                .itunesTrackId(itunesTrackId)
                .clipStartMs(clipStartMs)
                .moodEmoji(moodEmoji)
                .selectedVia(selectedVia)
                .searchKeyword(searchKeyword)
                .build();
    }

    @PrePersist
    private void setExpiryFromCreatedAt() {
        expiresAt = getCreatedAt().plus(Duration.ofHours(24));
    }

    public boolean isActiveAt(Instant now) {
        return status == TodaySongStatus.ACTIVE && expiresAt.isAfter(now);
    }

    public static Instant registrationDayStart(Instant now) {
        return now.atZone(SEOUL).toLocalDate().atStartOfDay(SEOUL).toInstant();
    }

    public void archive(Instant now) {
        status = TodaySongStatus.ARCHIVED;
        archivedAt = now;
    }

    public void delete(Instant now) {
        status = TodaySongStatus.DELETED;
        deletedAt = now;
    }
}
