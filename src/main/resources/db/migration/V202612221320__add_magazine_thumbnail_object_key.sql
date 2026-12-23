-- 인스타 CDN 주소는 만료되므로 썸네일을 자체 스토리지에 저장한다(HM-05).
-- null이면 아직 옮기지 못한 기존 게시물이다. thumbnail_url(CDN)을 쓰다가 다음 동기화 때 저장한다.
ALTER TABLE magazine_post
    ADD COLUMN thumbnail_object_key VARCHAR(500);
