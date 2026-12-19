CREATE TABLE notification_push_admission (
    member_id BIGINT NOT NULL,
    quota_date DATE NOT NULL,
    outbox_id BIGINT NOT NULL,
    admitted_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_notification_push_admission PRIMARY KEY (member_id, quota_date, outbox_id),
    CONSTRAINT fk_push_admission_member FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

-- Outbox/PIN 삭제 후에도 이미 사용한 할당을 보존하므로 해당 FK는 두지 않는다.
CREATE INDEX idx_push_admission_outbox ON notification_push_admission (member_id, outbox_id);
CREATE INDEX idx_push_admission_retention ON notification_push_admission (quota_date, member_id);

CREATE TABLE notification_push_pin_gate (
    member_id BIGINT NOT NULL,
    pin_id BIGINT NOT NULL,
    next_allowed_at TIMESTAMPTZ NOT NULL,
    last_outbox_id BIGINT NOT NULL,
    CONSTRAINT pk_notification_push_pin_gate PRIMARY KEY (member_id, pin_id),
    CONSTRAINT fk_push_pin_gate_member FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

CREATE INDEX idx_push_pin_gate_retention ON notification_push_pin_gate (next_allowed_at, member_id);
