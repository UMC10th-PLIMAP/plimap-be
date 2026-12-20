-- 관리자 활동 로그(ADM-08). 추가만 하고 수정·삭제하지 않는다.
-- 대상 회원이 탈퇴(하드 삭제)하거나 관리자 계정이 지워져도 로그는 남아야 하므로 member FK를 두지 않는다.
-- 이메일 원문·사진 URL 같은 개인정보는 저장하지 않는다(대상 ID와 결과 요약만).
CREATE TABLE admin_action_log
(
    id               BIGSERIAL PRIMARY KEY,
    admin_id         BIGINT       NOT NULL,
    action           VARCHAR(40)  NOT NULL,
    target_type      VARCHAR(20)  NOT NULL,
    target_id        VARCHAR(100) NOT NULL,
    target_member_id BIGINT,
    summary          VARCHAR(200),
    memo             VARCHAR(200),
    ip               VARCHAR(45),
    created_at       TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_admin_action_log_created_at ON admin_action_log (created_at);
CREATE INDEX idx_admin_action_log_target ON admin_action_log (target_type, target_id);
CREATE INDEX idx_admin_action_log_target_member_id ON admin_action_log (target_member_id);
