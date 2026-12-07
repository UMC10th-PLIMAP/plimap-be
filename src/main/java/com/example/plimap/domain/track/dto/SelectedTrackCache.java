package com.example.plimap.domain.track.dto;

public record SelectedTrackCache(
        Long itunesTrackId,
        String youtubeVideoId,
        String title,
        String artistName,
        String albumTitle,
        String albumImageUrl,
        String previewUrl,
        Integer durationMs,
        String primaryGenreName
) {

    // 장르가 없는 이전 캐시·테스트용
    public SelectedTrackCache(
            Long itunesTrackId, String youtubeVideoId, String title, String artistName,
            String albumTitle, String albumImageUrl, String previewUrl, Integer durationMs
    ) {
        this(itunesTrackId, youtubeVideoId, title, artistName, albumTitle, albumImageUrl,
                previewUrl, durationMs, null);
    }

    public static SelectedTrackCache from(
            TrackMetadataCache metadata,
            String youtubeVideoId
    ) {
        return new SelectedTrackCache(
                metadata.itunesTrackId(),
                youtubeVideoId,
                metadata.title(),
                metadata.artistName(),
                metadata.albumTitle(),
                metadata.albumImageUrl(),
                metadata.previewUrl(),
                metadata.durationMs(),
                metadata.primaryGenreName()
        );
    }
}
