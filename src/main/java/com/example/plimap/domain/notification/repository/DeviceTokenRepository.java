package com.example.plimap.domain.notification.repository;

import com.example.plimap.domain.notification.entity.DeviceToken;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    @Modifying
    @Query(value = "DELETE FROM device_token WHERE fcm_session_id = :sessionId", nativeQuery = true)
    int deleteSession(@Param("sessionId") UUID sessionId);

    @Query(value = """
            SELECT EXISTS (
                SELECT 1 FROM device_token d
                JOIN fcm_session s ON s.id = d.fcm_session_id AND s.member_id = d.member_id
                JOIN member m ON m.id = d.member_id
                WHERE s.id = :sessionId AND d.member_id = :memberId
                  AND d.token = :token AND d.registration_version = :version
                  AND s.revoked_at IS NULL AND s.expires_at > CURRENT_TIMESTAMP
                  AND m.deleted_at IS NULL AND m.status = 'ACTIVE'
            )
            """, nativeQuery = true)
    boolean isCurrentEligibleRegistration(@Param("memberId") Long memberId, @Param("sessionId") UUID sessionId,
                                          @Param("token") String token, @Param("version") UUID version);
}
