ALTER TABLE notification
    ALTER COLUMN actor_id DROP NOT NULL,
    ADD COLUMN save_count INTEGER,
    DROP CONSTRAINT chk_notification_type,
    DROP CONSTRAINT chk_notification_pin_required,
    ADD CONSTRAINT chk_notification_type CHECK (
        type IN ('FOLLOW', 'PIN_CREATED', 'PIN_LIKED', 'PIN_SAVED', 'PIN_SAVE_MILESTONE',
                 'WELCOME', 'FIRST_PIN_REMINDER', 'REPORT_RESOLVED', 'SUSPENSION_LIFTED')
    ),
    ADD CONSTRAINT chk_notification_actor_required CHECK (
        (actor_id IS NOT NULL) = (type IN ('FOLLOW', 'PIN_CREATED', 'PIN_LIKED', 'PIN_SAVED'))
    ),
    ADD CONSTRAINT chk_notification_pin_required CHECK (
        (pin_id IS NOT NULL) = (type IN ('PIN_CREATED', 'PIN_LIKED', 'PIN_SAVED', 'PIN_SAVE_MILESTONE'))
    ),
    ADD CONSTRAINT chk_notification_save_count CHECK (
        (type = 'PIN_SAVE_MILESTONE' AND save_count IS NOT NULL AND save_count IN (5, 10, 50, 100))
        OR (type <> 'PIN_SAVE_MILESTONE' AND save_count IS NULL)
    );
