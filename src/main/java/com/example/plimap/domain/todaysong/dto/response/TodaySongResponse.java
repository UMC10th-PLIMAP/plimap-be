package com.example.plimap.domain.todaysong.dto.response;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.enums.MoodEmoji;
import com.example.plimap.domain.track.entity.Track;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

public final class TodaySongResponse {

    private TodaySongResponse() {
    }

    public record EmojiList(
            @Schema(description = "표시 순서 오름차순으로 정렬된 기분 이모지 목록") List<EmojiItem> emojis,
            @Schema(description = "회원의 최근 선택 이모지 ID. 등록 최신순으로 중복 없이 최대 4개") List<String> recentEmojiIds
    ) {}

    public record EmojiItem(
            @Schema(example = "sun") String emojiId,
            @Schema(example = "행복") String label,
            String imageUrl,
            @Schema(description = "1부터 시작하는 표시 순서", example = "1") int displayOrder,
            @Schema(description = "라벨과 함께 앱의 검색에 사용하는 유사 감정 단어") List<String> keywords
    ) {
        public static EmojiItem from(MoodEmoji emoji) {
            return new EmojiItem(
                    emoji.getEmojiId(), emoji.getLabel(), emoji.getImageUrl(), emoji.getDisplayOrder(), emoji.getKeywords()
            );
        }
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

    public record MyReaction(@Schema(nullable = true, example = "heart") String myReactionEmojiId) {}

    public record RecentReactor(Long memberId, String profileImageUrl) {}

    public record ReactionSummary(long count, List<RecentReactor> recentReactors) {}

    public record ReactionItem(
            Long memberId, String nickname, String profileImageUrl, String emojiId, Instant updatedAt
    ) {}

    public record Pagination(String nextCursor, boolean hasNext, int pageSize) {}

    public record ReactionList(long count, List<ReactionItem> reactions, Pagination pagination) {}

    public record Detail(
            Long todaySongId,
            Author author,
            TrackInfo track,
            int clipStartMs,
            String emojiId,
            String moodLabel,
            Instant createdAt,
            Instant expiresAt,
            @JsonProperty("isMine") boolean isMine,
            @JsonInclude(JsonInclude.Include.NON_NULL) ReactionSummary reactionSummary,
            @JsonUnwrapped MyReaction myReaction
    ) {
        public static Detail from(TodaySong song, String profileImageUrl, ReactionSummary summary, MyReaction reaction) {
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
                    song.getExpiresAt(),
                    summary != null,
                    summary,
                    reaction
            );
        }
    }

    public record HomeSlots(
            @Schema(description = "내 활성 오늘의 곡. 활성 곡이 없으면 null", nullable = true) MySlot myTodaySong,
            @Schema(description = "오늘의 곡을 지금 등록할 수 있는지 여부") boolean canRegister,
            @Schema(description = "화면 노출 및 상세 스와이프 순서로 정렬한 타인 슬롯. 팔로잉은 모두 포함하며 9개 미만이면 최대 9개까지 채움")
            List<Slot> slots
    ) {}

    public record MySlot(
            Long todaySongId,
            String albumCoverUrl,
            String emojiId,
            String moodLabel,
            Instant expiresAt,
            @JsonProperty("isViewed") @Schema(description = "조회자가 내 곡의 상세를 봤는지 여부") boolean isViewed
    ) {
        public static MySlot from(TodaySong song, boolean isViewed) {
            return new MySlot(song.getId(), song.getTrack().getAlbumImageUrl(),
                    song.getMoodEmoji().getEmojiId(), song.getMoodEmoji().getLabel(), song.getExpiresAt(), isViewed);
        }
    }

    public record Slot(
            Long todaySongId,
            Author author,
            String albumCoverUrl,
            String emojiId,
            String moodLabel,
            Instant createdAt,
            Instant expiresAt,
            SlotSource source,
            @JsonProperty("isFollowing") boolean isFollowing,
            @JsonProperty("isViewed") @Schema(description = "조회자가 이 곡의 상세를 봤는지 여부") boolean isViewed
    ) {
        public static Slot from(TodaySong song, String profileImageUrl, SlotSource source, boolean isViewed) {
            Member member = song.getMember();
            return new Slot(
                    song.getId(), new Author(member.getId(), member.getNickname(), profileImageUrl),
                    song.getTrack().getAlbumImageUrl(), song.getMoodEmoji().getEmojiId(), song.getMoodEmoji().getLabel(),
                    song.getCreatedAt(), song.getExpiresAt(), source, source == SlotSource.FOLLOWING, isViewed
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
