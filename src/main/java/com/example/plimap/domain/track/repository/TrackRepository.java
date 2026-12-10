package com.example.plimap.domain.track.repository;

import com.example.plimap.domain.track.entity.Track;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TrackRepository extends JpaRepository<Track, Long> {

    Optional<Track> findByProviderAndProviderTrackId(String provider, String providerTrackId);

    boolean existsByProviderAndProviderTrackId(String provider, String providerTrackId);

    // iTunes 곡 ID가 연결된 곡(ADM-07). 곡 하나에만 연결되므로 많아야 하나다.
    @Query(value = """
            SELECT t.* FROM track t JOIN track_itunes_link l ON l.track_id = t.id
            WHERE l.itunes_track_id = :itunesTrackId
            """, nativeQuery = true)
    Optional<Track> findByItunesTrackId(@Param("itunesTrackId") Long itunesTrackId);

    // 같은 곡을 동시에 바꾸는 관리자 요청을 순서대로 처리한다(영상 교체).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Track t where t.id = :trackId")
    Optional<Track> findByIdForUpdate(@Param("trackId") Long trackId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Track t set t.providerTrackId = :videoId where t.id = :trackId")
    int updateProviderTrackId(@Param("trackId") Long trackId, @Param("videoId") String videoId);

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

    // 곡에 iTunes 곡 ID를 연결한다. 이미 연결된 ID는 먼저 연결된 곡을 유지한다(ADM-07).
    @Modifying
    @Query(value = """
            INSERT INTO track_itunes_link (itunes_track_id, track_id) VALUES (:itunesTrackId, :trackId)
            ON CONFLICT (itunes_track_id) DO NOTHING
            """, nativeQuery = true)
    void linkItunesTrack(@Param("itunesTrackId") Long itunesTrackId, @Param("trackId") Long trackId);

    @Query(value = """
            SELECT itunes_track_id FROM track_itunes_link WHERE track_id = :trackId ORDER BY itunes_track_id
            """, nativeQuery = true)
    List<Long> findItunesTrackIdsByTrackId(@Param("trackId") Long trackId);
}
