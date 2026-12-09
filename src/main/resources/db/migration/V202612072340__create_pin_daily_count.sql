-- 대시보드 일별 핀 등록 수(ADM-01). 회원 탈퇴는 핀을 하드 삭제하므로(정책 2-2) 핀 행을 세면 지난 날짜의 수가 줄어든다.
-- 등록할 때 날짜별로 1씩 더해 따로 남긴다. 내부 계정·관리자의 핀은 더하지 않는다.
CREATE TABLE pin_daily_count
(
    registered_on DATE NOT NULL,
    pin_count     INT  NOT NULL,
    CONSTRAINT pk_pin_daily_count PRIMARY KEY (registered_on),
    CONSTRAINT chk_pin_daily_count_pin_count CHECK (pin_count >= 0)
);

-- 지금 남아 있는 핀(삭제된 핀 포함)으로 지난 날짜를 채운다.
INSERT INTO pin_daily_count (registered_on, pin_count)
SELECT p.registered_on, COUNT(*)
FROM pin p
         JOIN member m ON m.id = p.member_id
WHERE p.registered_on IS NOT NULL
  AND m.is_internal = FALSE
  AND m.role <> 'ADMIN'
GROUP BY p.registered_on;
