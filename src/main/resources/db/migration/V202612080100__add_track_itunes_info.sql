-- 곡 관리(ADM-07)용 iTunes 정보. 기존 곡은 비어 있고, 다음 핀 등록 때 채운다.
-- 싱글판·앨범판처럼 iTunes 곡 ID가 달라도 같은 영상이면 한 곡이 되므로, 곡에 연결된 iTunes 곡 ID는 모두 따로 남긴다.
-- iTunes 곡 ID 하나는 곡 하나에만 연결한다(먼저 연결된 곡 유지).
ALTER TABLE track
    ADD COLUMN itunes_genre VARCHAR(100);

CREATE TABLE track_itunes_link
(
    itunes_track_id BIGINT      NOT NULL,
    track_id        BIGINT      NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_track_itunes_link PRIMARY KEY (itunes_track_id),
    CONSTRAINT fk_track_itunes_link_track FOREIGN KEY (track_id) REFERENCES track (id) ON DELETE CASCADE
);

CREATE INDEX idx_track_itunes_link_track_id ON track_itunes_link (track_id);
