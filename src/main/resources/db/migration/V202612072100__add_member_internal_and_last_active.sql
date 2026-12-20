-- 관리자 회원 관리(ADM-05).
-- is_internal: 운영·테스트용 내부 계정. 관리자 목록에서 기본으로 빼고, 이후 통계·추천에서도 제외한다.
-- last_active_at: 최근 접속 시각. 로그인과 토큰 재발급 때 갱신하며, 기존 회원은 다음 접속 전까지 NULL이다.
ALTER TABLE member
    ADD COLUMN is_internal    BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN last_active_at TIMESTAMPTZ;
