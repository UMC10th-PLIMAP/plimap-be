CREATE TABLE fcm_session (
    id UUID NOT NULL,
    member_id BIGINT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT pk_fcm_session PRIMARY KEY (id),
    CONSTRAINT fk_fcm_session_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT uk_fcm_session_member UNIQUE (id, member_id)
);
CREATE INDEX idx_fcm_session_member ON fcm_session (member_id);
CREATE INDEX idx_fcm_session_expiry ON fcm_session (expires_at);

ALTER TABLE device_token
    ADD COLUMN fcm_session_id UUID,
    ADD COLUMN registration_version UUID,
    ADD CONSTRAINT fk_device_token_fcm_session FOREIGN KEY (fcm_session_id, member_id)
        REFERENCES fcm_session (id, member_id) ON DELETE CASCADE,
    ADD CONSTRAINT uk_device_token_fcm_session UNIQUE (fcm_session_id),
    ADD CONSTRAINT chk_device_token_registration_version
        CHECK ((fcm_session_id IS NULL) = (registration_version IS NULL));
