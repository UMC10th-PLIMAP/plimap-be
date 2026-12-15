CREATE TABLE notification_settings (
    member_id BIGINT NOT NULL,
    like_and_save_enabled BOOLEAN NOT NULL DEFAULT true,
    follow_enabled BOOLEAN NOT NULL DEFAULT true,
    like_and_save_enabled_since TIMESTAMPTZ,
    follow_enabled_since TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_notification_settings PRIMARY KEY (member_id),
    CONSTRAINT fk_notification_settings_member FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);
