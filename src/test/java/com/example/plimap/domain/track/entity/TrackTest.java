package com.example.plimap.domain.track.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TrackTest {

    @Test
    void iTunes_장르는_비어_있을_때만_채운다() {
        // given
        Track track = Track.create("YOUTUBE", "abcdefghijk", "title", "artist", null, null, null, null);

        // when
        track.recordItunesGenre(null);
        track.recordItunesGenre("K-Pop");
        track.recordItunesGenre("Rock");

        // then
        assertThat(track.getItunesGenre()).isEqualTo("K-Pop");
    }
}
