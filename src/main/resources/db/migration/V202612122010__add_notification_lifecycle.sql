ALTER TABLE notification
    ADD COLUMN group_date DATE,
    ADD COLUMN actor_count INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN withdrawn_at TIMESTAMPTZ,
    ADD COLUMN withdrawal_reason VARCHAR(20),
    ADD CONSTRAINT ck_notification_actor_count CHECK (actor_count >= 0),
    ADD CONSTRAINT ck_notification_group_type CHECK (group_date IS NULL OR type = 'PIN_LIKED'),
    ADD CONSTRAINT ck_notification_withdrawal CHECK (
        (withdrawn_at IS NULL AND withdrawal_reason IS NULL)
        OR (withdrawn_at IS NOT NULL AND withdrawal_reason IS NOT NULL AND withdrawal_reason IN ('LIKE_CANCELLED', 'UNFOLLOW', 'BLOCKED'))
    );

CREATE UNIQUE INDEX uk_notification_like_group ON notification (recipient_id, pin_id, group_date)
    WHERE group_date IS NOT NULL;

CREATE TABLE notification_like_contribution (
    notification_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_notification_like_contribution PRIMARY KEY (notification_id, actor_id),
    CONSTRAINT fk_like_contribution_notification FOREIGN KEY (notification_id)
        REFERENCES notification (id) ON DELETE CASCADE,
    CONSTRAINT fk_like_contribution_actor FOREIGN KEY (actor_id)
        REFERENCES member (id) ON DELETE CASCADE
);
CREATE INDEX idx_like_contribution_actor ON notification_like_contribution (actor_id, notification_id);

CREATE TABLE notification_follow_history (
    recipient_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    unfollowed_at TIMESTAMPTZ,
    notification_id BIGINT,
    blocked_at TIMESTAMPTZ,
    CONSTRAINT pk_notification_follow_history PRIMARY KEY (recipient_id, actor_id),
    CONSTRAINT fk_follow_history_recipient FOREIGN KEY (recipient_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_follow_history_actor FOREIGN KEY (actor_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_follow_history_notification FOREIGN KEY (notification_id) REFERENCES notification (id) ON DELETE SET NULL
);
CREATE INDEX idx_follow_history_actor ON notification_follow_history (actor_id);
CREATE INDEX idx_follow_history_notification ON notification_follow_history (notification_id);
