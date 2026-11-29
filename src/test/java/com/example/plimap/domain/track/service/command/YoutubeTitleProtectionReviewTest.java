package com.example.plimap.domain.track.service.command;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.track.dto.TrackMetadataCache;
import com.example.plimap.global.external.youtube.dto.YoutubeSearchResponse;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class YoutubeTitleProtectionReviewTest {

    @ParameterizedTest
    @MethodSource("rejectedCases")
    void 부분_문자열과_버전_내부의_제목_일치를_제외한다(String title, String artist, String videoTitle) {
        // given
        TrackMetadataCache metadata = new TrackMetadataCache(
                1L, title, artist, "Album", null, null, 1000, "Pop"
        );
        YoutubeSearchResponse.Item candidate = new YoutubeSearchResponse.Item(
                new YoutubeSearchResponse.Id("video"), new YoutubeSearchResponse.Snippet(videoTitle, artist)
        );
        // when
        boolean result = YoutubeCandidateValidator.matches(metadata, candidate);
        // then
        assertThat(result).as("%s -> %s", title, videoTitle).isFalse();
    }

    static Stream<Arguments> rejectedCases() {
        return Stream.of(
                Arguments.of("ON", "BTS", "BTS - Permission to Dance"),
                Arguments.of("I", "Artist", "Artist - I (Live Clip)"),
                Arguments.of("Clip", "Artist", "Artist - Clip (Live Clip)"),
                Arguments.of("Up", "Artist", "Artist - Up (Sped up)"),
                Arguments.of("Live", "Artist", "Artist - Live (Live Clip)"),
                Arguments.of("Cover", "Artist", "Artist - Cover (Cover)"),
                Arguments.of("Song", "Artist", "SongLive"),
                Arguments.of("Song", "Artist", "Song2"),
                Arguments.of("Song", "Artist", "Song\u034f"),
                Arguments.of("Song", "Artist", "한Song"),
                Arguments.of("Song", "Artist", "Song한"),
                Arguments.of("Clip", "Artist", "Clip Live Clip"),
                Arguments.of("Up", "Artist", "Up Sped up"),
                Arguments.of("Live", "Artist", "Live Live Clip"),
                Arguments.of("Cover", "Artist", "[Cover] Artist - Cover"),
                Arguments.of("Cover", "Artist", "Cover [Cover]"),
                Arguments.of("Live Clip", "Artist", "Live Clip (Live Clip)"),
                Arguments.of("Live Forever", "Artist", "Live Forever / Live Forevermore"),
                Arguments.of("Clip", "Artist", "Artist (Live Clip)"),
                Arguments.of("Playlist", "Artist", "Artist - Playlist [Playlist]"),
                Arguments.of("Cover (Cover)", "Artist", "Cover (Cover) [Remix]")
        );
    }

    @ParameterizedTest
    @MethodSource("acceptedCases")
    void 실제_제목의_키워드와_반복_제목_및_선택한_버전을_보호한다(String title, String videoTitle) {
        // given
        TrackMetadataCache metadata = new TrackMetadataCache(
                1L, title, "Artist", "Album", null, null, 1000, "Pop"
        );
        YoutubeSearchResponse.Item candidate = new YoutubeSearchResponse.Item(
                new YoutubeSearchResponse.Id("video"), new YoutubeSearchResponse.Snippet(videoTitle, "Artist")
        );
        // when
        boolean result = YoutubeCandidateValidator.matches(metadata, candidate);
        // then
        assertThat(result).as("%s -> %s", title, videoTitle).isTrue();
    }

    static Stream<Arguments> acceptedCases() {
        return Stream.of(
                Arguments.of("ON", "Artist - 'ON'"),
                Arguments.of("I", "Artist - I"),
                Arguments.of("Under Cover", "Artist - Under Cover"),
                Arguments.of("Live Forever", "Artist - Live Forever / Live Forever"),
                Arguments.of("Cover", "Artist - Cover / Cover"),
                Arguments.of("Cover", "Cover Cover"),
                Arguments.of("Live Clip", "Artist - Live Clip"),
                Arguments.of("I (Live Clip)", "Artist - I (Live Clip) [Live]"),
                Arguments.of("Up (Sped up)", "Artist - Up (Sped up)"),
                Arguments.of("Cover (Cover)", "Artist - Cover (Cover)"),
                Arguments.of("Live (Live)", "Artist - Live (Live) [Live Clip]"),
                Arguments.of("Song", "Songbird Live Song"),
                Arguments.of("Song", "한Song Live Song"),
                Arguments.of("Song", "Song\u034f Live Song"),
                Arguments.of("Cover", "Artist (Cover)"),
                Arguments.of("Cover", "Artist - [Cover]"),
                Arguments.of("Cover", "Artist (Cover) [Cover]"),
                Arguments.of("Live Clip", "Artist [Live Clip]"),
                Arguments.of("Playlist", "Artist [Playlist]"),
                Arguments.of("Under Cover", "Under Cover / Under Cover"),
                Arguments.of("Cover (Cover)", "Cover (Cover) / Cover (Cover)"),
                Arguments.of("Song [Live]", "Artist - Song [Live] [Live Clip]"),
                Arguments.of("Song (Live)", "Artist [Song (Live)]"),
                Arguments.of("(Cover)", "Artist - (Cover)")
        );
    }
}
