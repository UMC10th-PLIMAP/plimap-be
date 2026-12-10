ALTER TABLE pin
    ADD COLUMN daily_limit_applies BOOLEAN NOT NULL DEFAULT TRUE;

DROP INDEX uk_pin_member_registered_on;

-- 삭제된 핀도 일반 등록에 대한 하루 한도를 사용한다.
CREATE UNIQUE INDEX uk_pin_member_registered_on
    ON pin (member_id, registered_on)
    WHERE daily_limit_applies;

-- 내 프로필의 등록 이력 조회와 TESTER 회수 후 일일 한도 검사는 모든 등록을 조회한다.
CREATE INDEX idx_pin_member_registered_on
    ON pin (member_id, registered_on)
    WHERE registered_on IS NOT NULL;
