ALTER TABLE notification_push_outbox
    DROP CONSTRAINT ck_push_digest_parent,
    ADD CONSTRAINT ck_push_digest_parent CHECK (
        digest_parent_id IS NULL OR (
            digest_parent_id <> id AND type IN ('PIN_LIKED', 'FOLLOW', 'PIN_SAVED', 'PIN_SAVE_MILESTONE')
        )
    );
