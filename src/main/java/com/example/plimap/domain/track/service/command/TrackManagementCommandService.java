package com.example.plimap.domain.track.service.command;

// 관리자 곡 관리(ADM-07) 변경. 장르 ID가 플리맵 장르 목록에 있는지는 호출하는 쪽에서 확인한다.
public interface TrackManagementCommandService {

    // genreId null은 '매핑 안 함'
    void saveGenreMapping(String itunesGenre, Long genreId, Long adminId);

    // genreId null은 곡 단위 지정 해제. 곡이 없으면 TRACK_NOT_FOUND
    void overrideGenre(Long trackId, Long genreId);

    // YouTube 영상을 바꾸고 커밋 후 그 곡의 재생 실패 캐시를 지운다(ADM-07 정책 4). 바꾸기 전 영상 ID를 돌려준다.
    // 곡이 없으면 TRACK_NOT_FOUND, 다른 곡이 쓰는 영상이면 YOUTUBE_VIDEO_ALREADY_USED
    String changeYoutubeVideo(Long trackId, String youtubeVideoId);

    // 지울 캐시가 있으면 true이고 커밋 후 지운다. iTunes 곡 ID가 연결되지 않은 곡은 지울 캐시가 없다.
    boolean clearPlaybackFailure(Long trackId);
}
