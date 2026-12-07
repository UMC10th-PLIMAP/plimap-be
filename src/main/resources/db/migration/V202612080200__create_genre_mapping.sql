-- 곡 관리(ADM-07) 장르 매핑. iTunes 장르를 플리맵 장르(genre)로 매핑한다.
-- genre_id가 null이면 '매핑 안 함'으로 정한 장르이고, 행이 없으면 아직 정하지 않은 장르다.
-- 처리 관리자 계정이 지워져도 기록은 남아야 하므로 updated_by에는 FK를 두지 않는다.
CREATE TABLE genre_mapping
(
    itunes_genre VARCHAR(100) NOT NULL,
    genre_id     BIGINT,
    updated_by   BIGINT       NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_genre_mapping PRIMARY KEY (itunes_genre),
    CONSTRAINT fk_genre_mapping_genre FOREIGN KEY (genre_id) REFERENCES genre (id)
);

-- 곡 단위 장르 지정. 매핑 표보다 우선한다.
ALTER TABLE track
    ADD COLUMN genre_override_id BIGINT,
    ADD CONSTRAINT fk_track_genre_override FOREIGN KEY (genre_override_id) REFERENCES genre (id);

CREATE INDEX idx_track_itunes_genre ON track (itunes_genre);
