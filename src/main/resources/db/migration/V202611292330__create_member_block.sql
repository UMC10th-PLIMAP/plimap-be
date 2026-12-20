CREATE TABLE member_block
(
    blocker_id BIGINT      NOT NULL,
    blocked_id BIGINT      NOT NULL,
    source     VARCHAR(10) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_member_block PRIMARY KEY (blocker_id, blocked_id),
    CONSTRAINT fk_member_block_blocker
        FOREIGN KEY (blocker_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_member_block_blocked
        FOREIGN KEY (blocked_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT chk_member_block_self CHECK (blocker_id <> blocked_id),
    CONSTRAINT chk_member_block_source CHECK (source IN ('MANUAL', 'REPORT'))
);

-- 양방향 차단 여부 확인(blocked 쪽에서 조회)용
CREATE INDEX idx_member_block_blocked_id ON member_block (blocked_id, blocker_id);
