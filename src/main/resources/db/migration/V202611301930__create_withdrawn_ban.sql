-- 탈퇴 후 같은 소셜 계정의 재가입을 14일간 막기 위한 기록. 이름·이메일·닉네임·회원 번호는 저장하지 않는다.
CREATE TABLE withdrawn_ban
(
    provider     VARCHAR(20) NOT NULL,
    subject_hash VARCHAR(64) NOT NULL,
    reason       VARCHAR(20) NOT NULL,
    banned_at    TIMESTAMPTZ NOT NULL,
    expires_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_withdrawn_ban PRIMARY KEY (provider, subject_hash),
    CONSTRAINT chk_withdrawn_ban_provider CHECK (provider IN ('KAKAO', 'GOOGLE', 'APPLE')),
    CONSTRAINT chk_withdrawn_ban_reason CHECK (reason IN ('VOLUNTARY', 'PENALTY'))
);

-- 만료 기록 정리용
CREATE INDEX idx_withdrawn_ban_expires_at ON withdrawn_ban (expires_at);
