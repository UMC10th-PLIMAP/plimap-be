ALTER TABLE notification_push_outbox ADD CONSTRAINT ck_push_outbox_status
    CHECK (status IN ('PENDING', 'CANCELLED'));

CREATE INDEX idx_push_outbox_pending_activity
    ON notification_push_outbox (recipient_id, actor_id, type, pin_id) WHERE status = 'PENDING';
