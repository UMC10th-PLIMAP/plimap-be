-- 벌점 이력(ADM-05). 핀·프로필 벌점 처리 때마다 한 줄씩 추가한다.
-- 회원 탈퇴는 하드 삭제이므로(정책 2-2) 이력도 회원과 함께 지운다.
-- 처리 관리자는 계정이 지워져도 이력이 남아야 하므로 FK를 두지 않는다(admin_action_log와 같음).
CREATE TABLE penalty_history
(
    id          BIGSERIAL PRIMARY KEY,
    member_id   BIGINT      NOT NULL,
    target_type VARCHAR(10) NOT NULL,
    target_id   BIGINT      NOT NULL,
    point_after INT         NOT NULL,
    sanction    VARCHAR(20) NOT NULL,
    admin_id    BIGINT      NOT NULL,
    memo        VARCHAR(200),
    -- 핀 벌점은 핀과 함께 그 핀의 신고가 삭제되므로(정책 1-5) 처리한 신고 수를 여기 남긴다.
    resolved_report_count INT NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_penalty_history_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX idx_penalty_history_member_id_created_at ON penalty_history (member_id, created_at);
