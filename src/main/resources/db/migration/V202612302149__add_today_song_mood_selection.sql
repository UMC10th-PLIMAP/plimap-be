ALTER TABLE today_song
    ADD COLUMN selected_via VARCHAR(6),
    ADD COLUMN search_keyword VARCHAR(20),
    ADD CONSTRAINT chk_today_song_mood_selection CHECK (
        CASE selected_via
            WHEN 'GRID' THEN search_keyword IS NULL
            WHEN 'SEARCH' THEN search_keyword IS NOT NULL AND char_length(search_keyword) BETWEEN 1 AND 20
            ELSE selected_via IS NULL AND search_keyword IS NULL
        END
    );
