-- 탈퇴 통계(ADM-01 이번 달 탈퇴 수)용 기록. withdrawn_ban은 14일 뒤 지워지므로 따로 남긴다.
-- 회원을 특정할 수 있는 값(회원 번호·소셜 계정)은 저장하지 않고 사유와 시각만 둔다. 내부 계정의 탈퇴는 남기지 않는다.
CREATE TABLE member_withdrawal_record
(
    id           BIGSERIAL PRIMARY KEY,
    reason       VARCHAR(20) NOT NULL,
    withdrawn_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_member_withdrawal_record_reason CHECK (reason IN ('VOLUNTARY', 'PENALTY'))
);

CREATE INDEX idx_member_withdrawal_record_withdrawn_at ON member_withdrawal_record (withdrawn_at);
