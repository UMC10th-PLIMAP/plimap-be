ALTER TABLE place
    ADD COLUMN first_pin_state VARCHAR(16) NOT NULL DEFAULT 'LEGACY_PENDING',
    ADD COLUMN first_pin_id BIGINT,
    ADD CONSTRAINT fk_place_first_pin FOREIGN KEY (first_pin_id) REFERENCES pin(id)
        DEFERRABLE INITIALLY DEFERRED,
    ADD CONSTRAINT ck_place_first_pin_state CHECK (
        (first_pin_state = 'ACTIVE' AND first_pin_id IS NOT NULL)
        OR (first_pin_state IN ('LEGACY_PENDING', 'UNREGISTERED', 'DISABLED') AND first_pin_id IS NULL)
    );

ALTER TABLE place ALTER COLUMN first_pin_state SET DEFAULT 'UNREGISTERED';
CREATE UNIQUE INDEX uk_place_first_pin ON place (first_pin_id) WHERE first_pin_id IS NOT NULL;

ALTER TABLE notification
    DROP CONSTRAINT ck_notification_withdrawal,
    ADD CONSTRAINT ck_notification_withdrawal CHECK (
        (withdrawn_at IS NULL AND withdrawal_reason IS NULL)
        OR (withdrawn_at IS NOT NULL AND withdrawal_reason IS NOT NULL
            AND withdrawal_reason IN ('LIKE_CANCELLED', 'UNFOLLOW', 'BLOCKED', 'SAVE_CANCELLED'))
    );

CREATE TABLE pin_save_milestone (
    pin_id BIGINT NOT NULL REFERENCES pin(id) ON DELETE CASCADE,
    step INTEGER NOT NULL,
    reached_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    event_id UUID NOT NULL,
    CONSTRAINT pk_pin_save_milestone PRIMARY KEY (pin_id, step),
    CONSTRAINT uk_pin_save_milestone_event UNIQUE (event_id),
    CONSTRAINT ck_pin_save_milestone_step CHECK (step IN (1, 5, 10, 50, 100))
);
