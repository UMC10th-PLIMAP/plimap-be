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

-- 기본 매핑(노션 ADM-07 부록 '노래 장르 14개'의 iTunes 장르 매핑 표). iTunes 검색(country=US)의 primaryGenreName 기준이다.
-- 관리자가 아니라 배포 시 넣은 값이라 updated_by는 0으로 둔다.
INSERT INTO genre_mapping (itunes_genre, genre_id, updated_by, updated_at)
SELECT m.itunes_genre, g.id, 0, CURRENT_TIMESTAMP
FROM (VALUES ('K-Pop', 'K-POP'),
             ('Hip-Hop/Rap', '힙합/랩'),
             ('Korean Hip-Hop', '힙합/랩'),
             ('R&B/Soul', 'R&B/소울'),
             ('Alternative', '인디'),
             ('Korean Indie', '인디'),
             ('Indie Pop', '인디'),
             ('Indie Rock', '인디'),
             ('Rock', '록/밴드'),
             ('Korean Rock', '록/밴드'),
             ('Pop', '팝'),
             ('Dance', '댄스'),
             ('Electronic', '댄스'),
             ('Soundtrack', 'OST'),
             ('Singer/Songwriter', '포크/어쿠스틱'),
             ('Folk', '포크/어쿠스틱'),
             ('Korean Folk-Pop', '포크/어쿠스틱'),
             ('Trot', '트로트'),
             ('Jazz', '재즈'),
             ('J-Pop', 'J-POP'),
             ('Anime', 'J-POP'),
             ('Classical', '클래식'),
             ('Orchestral', '클래식'),
             ('New Age', '연주곡'),
             ('Instrumental', '연주곡')) AS m(itunes_genre, genre_name)
         JOIN genre g ON g.name = m.genre_name;
