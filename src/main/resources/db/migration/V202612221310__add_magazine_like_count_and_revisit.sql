-- 홈 매거진(HM-05) 슬롯 선정 기준. POPULAR는 좋아요 수, STORY는 마지막으로 재추천한 날짜(KST)로 고른다.
ALTER TABLE magazine_post
    ADD COLUMN like_count        INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN last_revisited_on DATE;
