-- 주간 랭킹 제외 곡(ADM-06). 어뷰징 대응으로 관리자가 지정하며, 다음 배치부터 집계에서 뺀다.
-- 처리 관리자 계정이 지워져도 기록은 남아야 하므로 admin_id에는 FK를 두지 않는다.
CREATE TABLE ranking_excluded_track
(
    track_id   BIGINT      NOT NULL,
    admin_id   BIGINT      NOT NULL,
    reason     VARCHAR(200),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_ranking_excluded_track PRIMARY KEY (track_id),
    CONSTRAINT fk_ranking_excluded_track_track FOREIGN KEY (track_id) REFERENCES track (id)
);
