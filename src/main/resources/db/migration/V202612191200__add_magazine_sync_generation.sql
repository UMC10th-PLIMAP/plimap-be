-- 동기화 실행 순번. 조회를 시작하기 전에 발급해, 인스턴스 시계와 관계없이 늦게 시작한 실행을 가린다.
CREATE SEQUENCE magazine_sync_generation_seq;

-- 마지막으로 게시물에 반영한 실행 순번. 이보다 먼저 시작한 실행의 목록은 반영하지 않는다.
ALTER TABLE magazine_sync_state
    ADD COLUMN applied_generation BIGINT NOT NULL DEFAULT 0;
