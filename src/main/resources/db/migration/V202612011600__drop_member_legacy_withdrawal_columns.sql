-- 탈퇴를 하드 삭제로 바꾸면서 이전 정책(익명 닉네임·탈퇴 사유·가입 provider)용 컬럼을 제거한다(정책 8).
-- 남아 있는 이전 정책 탈퇴자는 기동 시 LegacyWithdrawnMemberCleanup이 status·deleted_at·social_account로 정리하므로 이 컬럼이 필요 없다.
ALTER TABLE member
    DROP CONSTRAINT chk_member_withdrawn_nickname_length,
    DROP CONSTRAINT chk_member_join_provider,
    DROP CONSTRAINT chk_member_withdrawal_reason,
    DROP CONSTRAINT chk_member_withdrawal_reason_status,
    DROP COLUMN withdrawn_nickname,
    DROP COLUMN join_provider,
    DROP COLUMN withdrawal_reason;
