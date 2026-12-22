-- 이전 탈퇴 정책에서 쓰던 컬럼 삭제. 앱은 #409부터 읽고 쓰지 않으며, 이 버전이 dev·prod에 모두 배포된 뒤 추가한 Migration이다.
ALTER TABLE member
    DROP CONSTRAINT chk_member_withdrawn_nickname_length,
    DROP CONSTRAINT chk_member_join_provider,
    DROP CONSTRAINT chk_member_withdrawal_reason,
    DROP CONSTRAINT chk_member_withdrawal_reason_status,
    DROP COLUMN withdrawn_nickname,
    DROP COLUMN join_provider,
    DROP COLUMN withdrawal_reason;
