package com.example.plimap.domain.track.service.command;

// 관리자 곡 관리(ADM-07) 변경. 장르 ID가 플리맵 장르 목록에 있는지는 호출하는 쪽에서 확인한다.
public interface TrackManagementCommandService {

    // genreId null은 '매핑 안 함'
    void saveGenreMapping(String itunesGenre, Long genreId, Long adminId);

    // genreId null은 곡 단위 지정 해제. 곡이 없으면 TRACK_NOT_FOUND
    void overrideGenre(Long trackId, Long genreId);
}
