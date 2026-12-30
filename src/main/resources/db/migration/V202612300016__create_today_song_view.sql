CREATE TABLE today_song_view
(
    today_song_id BIGINT      NOT NULL,
    viewer_id     BIGINT      NOT NULL,
    viewed_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_today_song_view PRIMARY KEY (today_song_id, viewer_id),
    CONSTRAINT fk_today_song_view_song FOREIGN KEY (today_song_id) REFERENCES today_song (id) ON DELETE CASCADE,
    CONSTRAINT fk_today_song_view_viewer FOREIGN KEY (viewer_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_today_song_view_viewer ON today_song_view (viewer_id, today_song_id);
