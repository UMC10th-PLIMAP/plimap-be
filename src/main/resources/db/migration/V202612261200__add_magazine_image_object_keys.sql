-- 매거진 게시물 상세(HM-05-01)에 쓰는 카드뉴스 사진 전체의 스토리지 객체 키(올린 순서).
-- 비어 있거나 image_urls와 장수가 다르면 아직 옮기지 못한 것이다. image_urls(CDN)를 쓰다가 다음 동기화 때 저장한다.
ALTER TABLE magazine_post
    ADD COLUMN image_object_keys TEXT[] NOT NULL DEFAULT '{}';
