-- 홈 매거진(HM-05) 인스타그램 게시물과 동기화 상태(ADM-06).
-- 게시물은 동기화로만 들어오고, 관리자는 노출(visible)만 바꾼다. 인스타에서 지운 게시물은 다음 동기화에서 지운다.
-- 인스타 CDN 이미지 주소는 만료되므로 동기화할 때마다 덮어쓴다.
CREATE TABLE magazine_post
(
    id            BIGSERIAL,
    instagram_id  VARCHAR(64) NOT NULL,
    caption       TEXT,
    title         VARCHAR(200),
    media_type    VARCHAR(20) NOT NULL,
    thumbnail_url TEXT,
    image_urls    TEXT[]      NOT NULL DEFAULT '{}',
    permalink     TEXT        NOT NULL,
    posted_at     TIMESTAMPTZ NOT NULL,
    visible       BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_magazine_post PRIMARY KEY (id),
    CONSTRAINT uk_magazine_post_instagram_id UNIQUE (instagram_id)
);

CREATE INDEX idx_magazine_post_posted_at ON magazine_post (posted_at DESC);

-- 마지막 동기화 결과. 행은 id = 1 하나만 둔다.
CREATE TABLE magazine_sync_state
(
    id             SMALLINT    NOT NULL,
    last_synced_at TIMESTAMPTZ,
    last_status    VARCHAR(20),
    last_error     VARCHAR(500),
    CONSTRAINT pk_magazine_sync_state PRIMARY KEY (id),
    CONSTRAINT ck_magazine_sync_state_single_row CHECK (id = 1)
);

INSERT INTO magazine_sync_state (id) VALUES (1);
