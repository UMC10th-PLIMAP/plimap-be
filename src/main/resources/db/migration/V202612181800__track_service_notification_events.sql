CREATE TABLE notification_onboarding (
    member_id BIGINT PRIMARY KEY REFERENCES member(id) ON DELETE CASCADE,
    reminder_due_at TIMESTAMPTZ NOT NULL,
    reminder_processed_at TIMESTAMPTZ
);
CREATE INDEX idx_notification_onboarding_due
    ON notification_onboarding (reminder_due_at, member_id) WHERE reminder_processed_at IS NULL;

CREATE TABLE notification_first_pin (
    member_id BIGINT PRIMARY KEY REFERENCES member(id) ON DELETE CASCADE
);

-- 신고와 신고자가 삭제되어도 신고별 소비 이력은 보존한다.
CREATE TABLE notification_report_resolution (
    report_id BIGINT PRIMARY KEY,
    reporter_id BIGINT
);
CREATE INDEX idx_notification_report_resolution_pending
    ON notification_report_resolution (report_id) WHERE reporter_id IS NOT NULL;
