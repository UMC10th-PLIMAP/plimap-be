CREATE TABLE today_song_reaction_notice (
    today_song_id BIGINT NOT NULL,
    last_notified_tier INTEGER NOT NULL DEFAULT 0,
    dispatch_at TIMESTAMPTZ,
    CONSTRAINT pk_today_song_reaction_notice PRIMARY KEY (today_song_id),
    CONSTRAINT fk_today_song_reaction_notice_song FOREIGN KEY (today_song_id)
        REFERENCES today_song (id) ON DELETE CASCADE,
    CONSTRAINT ck_today_song_reaction_notice_tier CHECK (last_notified_tier >= 0)
);

CREATE INDEX idx_today_song_reaction_notice_dispatch
    ON today_song_reaction_notice (dispatch_at, today_song_id) WHERE dispatch_at IS NOT NULL;

ALTER TABLE notification
    ADD COLUMN today_song_id BIGINT,
    ADD COLUMN reaction_emoji_id VARCHAR(32),
    ADD CONSTRAINT fk_notification_today_song FOREIGN KEY (today_song_id)
        REFERENCES today_song (id) ON DELETE CASCADE,
    DROP CONSTRAINT chk_notification_type,
    ADD CONSTRAINT chk_notification_type CHECK (
        type IN ('FOLLOW', 'PIN_CREATED', 'PIN_LIKED', 'PIN_SAVED', 'PIN_SAVE_MILESTONE',
                 'WELCOME', 'FIRST_PIN_REMINDER', 'REPORT_RESOLVED', 'SUSPENSION_LIFTED', 'TODAY_SONG_REACTION')
    ),
    DROP CONSTRAINT chk_notification_actor_required,
    ADD CONSTRAINT chk_notification_actor_required CHECK (
        (actor_id IS NOT NULL) = (type IN ('FOLLOW', 'PIN_CREATED', 'PIN_LIKED', 'PIN_SAVED')
            OR (type = 'TODAY_SONG_REACTION' AND actor_count > 0))
    ),
    ADD CONSTRAINT chk_notification_today_song CHECK (
        (today_song_id IS NOT NULL) = (type = 'TODAY_SONG_REACTION')
        AND (reaction_emoji_id IS NOT NULL) = (type = 'TODAY_SONG_REACTION' AND actor_count > 0)
    );

CREATE UNIQUE INDEX uk_notification_today_song ON notification (today_song_id) WHERE today_song_id IS NOT NULL;

ALTER TABLE notification_settings
    ADD COLUMN today_song_reaction_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN today_song_reaction_enabled_since TIMESTAMPTZ;

ALTER TABLE notification_push_outbox
    ADD COLUMN reaction_tier INTEGER,
    ADD CONSTRAINT ck_push_reaction_tier CHECK (
        (reaction_tier IS NOT NULL) = (type = 'TODAY_SONG_REACTION') AND (reaction_tier IS NULL OR reaction_tier > 0)
    ),
    DROP CONSTRAINT ck_push_digest_parent,
    ADD CONSTRAINT ck_push_digest_parent CHECK (
        digest_parent_id IS NULL OR (
            digest_parent_id <> id AND type IN ('PIN_LIKED', 'FOLLOW', 'PIN_SAVED', 'PIN_SAVE_MILESTONE', 'TODAY_SONG_REACTION')
        )
    );
