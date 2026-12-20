ALTER TABLE member
    ADD COLUMN representative_track_id BIGINT;

ALTER TABLE member
    ADD CONSTRAINT fk_member_representative_track_id
        FOREIGN KEY (representative_track_id)
            REFERENCES track (id);