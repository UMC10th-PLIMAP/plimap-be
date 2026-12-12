package com.example.plimap.domain.notification.service.command;

import java.time.Duration;
import java.util.UUID;

public interface FcmSessionCommandService {
    UUID create(Long memberId, Duration lifetime);
    void extend(Long memberId, UUID sessionId, Duration lifetime);
    void register(Long memberId, UUID sessionId, String token);
    void delete(Long memberId, UUID sessionId);
    void revoke(Long memberId, UUID sessionId);
    boolean deleteUnregistered(UUID sessionId, String token, UUID registrationVersion);
}
