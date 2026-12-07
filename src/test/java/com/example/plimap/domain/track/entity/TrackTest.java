package com.example.plimap.domain.track.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TrackTest {

    @Test
    void iTunes_정보는_비어_있을_때만_채운다() {
        // given
        Track track = Track.create("YOUTUBE", "abcdefghijk", "title", "artist", null, null, null, null);

        // when
        track.recordItunesInfo(null, "Pop");
        track.recordItunesInfo(1L, "K-Pop");
        track.recordItunesInfo(2L, "Rock");

        // then
        assertThat(track.getItunesTrackId()).isEqualTo(1L);
        assertThat(track.getItunesGenre()).isEqualTo("K-Pop");
    }

    @Test
    void 장르_없이_먼저_기록돼도_같은_iTunes_곡이면_장르를_채운다() {
        // given
        Track track = Track.create("YOUTUBE", "abcdefghijk", "title", "artist", null, null, null, null);
        track.recordItunesInfo(1L, null);

        // when
        track.recordItunesInfo(2L, "Rock");
        track.recordItunesInfo(1L, "K-Pop");

        // then
        assertThat(track.getItunesTrackId()).isEqualTo(1L);
        assertThat(track.getItunesGenre()).isEqualTo("K-Pop");
    }
}
