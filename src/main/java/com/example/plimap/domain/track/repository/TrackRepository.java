package com.example.plimap.domain.track.repository;

import com.example.plimap.domain.track.entity.Track;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TrackRepository extends JpaRepository<Track, Long> {

    Optional<Track> findByProviderAndProviderTrackId(String provider, String providerTrackId);

    @Modifying
    @Query(value = """
            INSERT INTO track (provider, provider_track_id, title, artist_name, album_title,
                               album_image_url, preview_url, duration_ms, created_at, updated_at)
            VALUES (:#{#track.provider}, :#{#track.providerTrackId}, :#{#track.title},
                    :#{#track.artistName}, :#{#track.albumTitle}, :#{#track.albumImageUrl},
                    :#{#track.previewUrl}, :#{#track.durationMs}, :#{#track.createdAt}, :#{#track.updatedAt})
            ON CONFLICT (provider, provider_track_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("track") Track track);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Track t set t.genreOverrideId = :genreId where t.id = :trackId")
    int updateGenreOverride(@Param("trackId") Long trackId, @Param("genreId") Long genreId);
}
