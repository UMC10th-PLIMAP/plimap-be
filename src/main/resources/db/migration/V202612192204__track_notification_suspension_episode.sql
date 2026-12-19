CREATE TABLE notification_suspension_episode (
    episode_id UUID PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES member(id) ON DELETE CASCADE,
    notify_lift BOOLEAN NOT NULL,
    lifted_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX uk_notification_open_suspension
    ON notification_suspension_episode (member_id) WHERE lifted_at IS NULL;
CREATE INDEX idx_notification_suspension_member ON notification_suspension_episode (member_id);
