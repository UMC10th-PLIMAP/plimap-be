ALTER TABLE pin_like ADD COLUMN notification_event_id UUID;
ALTER TABLE member_follow
    ADD COLUMN notification_event_id UUID,
    ADD COLUMN notification_event_at TIMESTAMPTZ;
