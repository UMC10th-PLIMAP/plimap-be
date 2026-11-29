package com.example.plimap.domain.todaysong.dto.response;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.track.entity.Track;
import java.time.Instant;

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

    public record Author(Long memberId, String nickname, String profileImageUrl) {}

    public record TrackInfo(
            Long itunesTrackId,
            String youtubeVideoId,
            String title,
            String artist,
            String albumCoverUrl
    ) {}
}
