ALTER TABLE member
    DROP CONSTRAINT chk_member_role,
    ADD CONSTRAINT chk_member_role CHECK (role IN ('USER', 'ADMIN', 'TESTER'));
