ALTER TABLE notification_push_outbox
    ADD COLUMN digest_parent_id BIGINT,
    ADD CONSTRAINT fk_push_digest_parent FOREIGN KEY (digest_parent_id)
        REFERENCES notification_push_outbox(id) ON DELETE CASCADE,
    ADD CONSTRAINT ck_push_digest_parent CHECK (
        digest_parent_id IS NULL OR (digest_parent_id <> id AND type IN ('PIN_LIKED', 'FOLLOW'))
    ),
    DROP CONSTRAINT ck_notification_push_outbox_window,
    ADD CONSTRAINT ck_notification_push_outbox_window CHECK (available_at <= expires_at);

CREATE INDEX idx_push_digest_children ON notification_push_outbox (digest_parent_id, id)
    WHERE digest_parent_id IS NOT NULL;

CREATE INDEX idx_push_dispatch_due ON notification_push_outbox (available_at, id)
    WHERE status = 'PENDING' AND admission_block_reason IS NULL AND digest_parent_id IS NULL;

CREATE INDEX idx_push_dispatch_expiry ON notification_push_outbox (expires_at, id)
    WHERE status = 'PENDING' OR type = 'NIGHT_DIGEST';
