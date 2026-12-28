CREATE TABLE today_song_reaction
(
    today_song_id     BIGINT      NOT NULL,
    member_id         BIGINT      NOT NULL,
    reaction_emoji_id VARCHAR(32) NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_today_song_reaction PRIMARY KEY (today_song_id, member_id),
    CONSTRAINT fk_today_song_reaction_song FOREIGN KEY (today_song_id) REFERENCES today_song (id) ON DELETE CASCADE,
    CONSTRAINT fk_today_song_reaction_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_today_song_reaction_created ON today_song_reaction (today_song_id, created_at, member_id);
