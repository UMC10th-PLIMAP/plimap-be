-- 핀 등록은 모든 계정 하루 1회다(정책 2-4). 등록일(KST)을 저장하고 (회원, 등록일) 유니크로 동시 요청까지 막는다.
-- 삭제된 핀도 그날 등록으로 세므로 deleted_at 조건을 두지 않는다.
-- 기존 핀은 NULL로 둔다. NULL끼리는 유니크 비교 대상이 아니라 기존 데이터(하루 여러 건)와 충돌하지 않는다.
ALTER TABLE pin
    ADD COLUMN registered_on DATE;

CREATE UNIQUE INDEX uk_pin_member_registered_on
    ON pin (member_id, registered_on);
