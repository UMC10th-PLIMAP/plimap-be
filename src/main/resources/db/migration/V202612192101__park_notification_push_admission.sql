ALTER TABLE notification_push_outbox
    ADD COLUMN admission_block_reason VARCHAR(30),
    ADD COLUMN admission_blocked_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_push_outbox_admission_block CHECK (
        (admission_block_reason IS NULL AND admission_blocked_at IS NULL)
        OR (admission_block_reason IS NOT NULL AND admission_blocked_at IS NOT NULL
            AND admission_block_reason IN ('DAILY_LIMIT', 'PIN_HOURLY_LIMIT'))
    );

CREATE INDEX idx_push_outbox_admission_due ON notification_push_outbox (available_at, id)
    WHERE status = 'PENDING' AND admission_block_reason IS NULL;
