-- 회원 탈퇴는 하드 삭제다(정책 2-2). 회원에 딸린 장르와 오늘의 노래는 회원과 함께 지운다.
ALTER TABLE member_genre
    DROP CONSTRAINT fk_member_genre_member,
    ADD CONSTRAINT fk_member_genre_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE;

ALTER TABLE today_song
    DROP CONSTRAINT fk_today_song_member,
    ADD CONSTRAINT fk_today_song_member
        FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE;
