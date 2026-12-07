-- 곡 관리(ADM-07)용 iTunes 정보. 기존 곡은 null이며, 다음 핀 등록 때 채운다.
-- 한 iTunes 곡이 예전에 서로 다른 영상으로 여러 곡이 됐을 수 있어 유일 제약은 두지 않는다.
ALTER TABLE track
    ADD COLUMN itunes_track_id BIGINT,
    ADD COLUMN itunes_genre    VARCHAR(100);

CREATE INDEX idx_track_itunes_track_id ON track (itunes_track_id);
