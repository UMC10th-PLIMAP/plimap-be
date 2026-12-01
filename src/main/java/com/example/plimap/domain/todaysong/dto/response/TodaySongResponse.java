package com.example.plimap.domain.todaysong.dto.response;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.track.entity.Track;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

public final class TodaySongResponse {

    private TodaySongResponse() {
    }

    public record Created(
            Long todaySongId,
            String albumCoverUrl,
            String emojiId,
            String moodLabel,
            Instant expiresAt
    ) {
        public static Created from(TodaySong song) {
            return new Created(
                    song.getId(),
                    song.getTrack().getAlbumImageUrl(),
                    song.getMoodEmoji().getEmojiId(),
                    song.getMoodEmoji().getLabel(),
                    song.getExpiresAt()
            );
        }
    }

    public record Detail(
            Long todaySongId,
            Author author,
            TrackInfo track,
            int clipStartMs,
            String emojiId,
            String moodLabel,
            Instant createdAt,
            Instant expiresAt
    ) {
        public static Detail from(TodaySong song, String profileImageUrl) {
            Member member = song.getMember();
            Track track = song.getTrack();
            return new Detail(
                    song.getId(),
                    new Author(member.getId(), member.getNickname(), profileImageUrl),
                    new TrackInfo(
                            song.getItunesTrackId(),
                            track.getProviderTrackId(),
                            track.getTitle(),
                            track.getArtistName(),
                            track.getAlbumImageUrl()
                    ),
                    song.getClipStartMs(),
                    song.getMoodEmoji().getEmojiId(),
                    song.getMoodEmoji().getLabel(),
                    song.getCreatedAt(),
                    song.getExpiresAt()
            );
        }
    }

    public record HomeSlots(
            @Schema(description = "내 활성 오늘의 곡. 활성 곡이 없으면 null", nullable = true) Created myTodaySong,
            @Schema(description = "오늘의 곡을 지금 등록할 수 있는지 여부") boolean canRegister,
            @Schema(description = "화면 노출 및 상세 스와이프 순서로 정렬한 타인 슬롯. 최대 9개") List<Slot> slots
    ) {}

    public record Slot(
            Long todaySongId,
            Author author,
            String albumCoverUrl,
            String emojiId,
            String moodLabel,
            Instant createdAt,
            Instant expiresAt,
            SlotSource source,
            @JsonProperty("isFollowing") boolean isFollowing
    ) {
        public static Slot from(TodaySong song, String profileImageUrl, SlotSource source) {
            Member member = song.getMember();
            return new Slot(
                    song.getId(), new Author(member.getId(), member.getNickname(), profileImageUrl),
                    song.getTrack().getAlbumImageUrl(), song.getMoodEmoji().getEmojiId(), song.getMoodEmoji().getLabel(),
                    song.getCreatedAt(), song.getExpiresAt(), source, source == SlotSource.FOLLOWING
            );
        }
    }

    public enum SlotSource {
        FOLLOWING, GENRE_RECOMMENDATION, RECENT
    }

    public record Author(Long memberId, String nickname, String profileImageUrl) {}

    public record TrackInfo(
            Long itunesTrackId,
            String youtubeVideoId,
            String title,
            String artist,
            String albumCoverUrl
    ) {}
}
