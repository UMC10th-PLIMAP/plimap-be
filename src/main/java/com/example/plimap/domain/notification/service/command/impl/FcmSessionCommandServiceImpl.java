package com.example.plimap.domain.notification.service.command.impl;

import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.exception.MemberErrorCode;
import com.example.plimap.domain.member.exception.MemberException;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.notification.exception.FcmSessionErrorCode;
import com.example.plimap.domain.notification.exception.NotificationException;
import com.example.plimap.domain.notification.repository.DeviceTokenRepository;
import com.example.plimap.domain.notification.repository.FcmSessionRepository;
import com.example.plimap.domain.notification.service.command.FcmSessionCommandService;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class FcmSessionCommandServiceImpl implements FcmSessionCommandService {

    private final MemberRepository members;
    private final FcmSessionRepository sessions;
    private final DeviceTokenRepository tokens;

    @Override
    public UUID create(Long memberId, Duration lifetime) {
        lockActiveMember(memberId);
        UUID sessionId = UUID.randomUUID();
        sessions.insert(sessionId, memberId, Instant.now().plus(lifetime));
        return sessionId;
    }

    @Override
    public void extend(Long memberId, UUID sessionId, Duration lifetime) {
        lockActiveMember(memberId);
        requireActiveSession(memberId, sessionId);
        sessions.extend(sessionId, Instant.now().plus(lifetime));
    }

    @Override
    public void register(Long memberId, UUID sessionId, String token) {
        requireSessionId(sessionId);
        lockActiveMember(memberId);
        requireActiveSession(memberId, sessionId);
        try {
            sessions.releaseInactiveToken(token);
            sessions.registerToken(memberId, sessionId, token, UUID.randomUUID());
        } catch (DuplicateKeyException exception) {
            throw new NotificationException(FcmSessionErrorCode.TOKEN_CONFLICT);
        } catch (DataAccessException exception) {
            // SQL 예외 상세에는 토큰이 포함될 수 있다.
            throw new IllegalStateException("FCM registration write failed");
        }
    }

    @Override
    public void delete(Long memberId, UUID sessionId) {
        requireSessionId(sessionId);
        members.findByIdAndDeletedAtIsNullForUpdate(memberId)
                .orElseThrow(() -> new NotificationException(FcmSessionErrorCode.SESSION_INACTIVE));
        requireActiveSession(memberId, sessionId);
        tokens.deleteSession(sessionId);
    }

    @Override
    public void revoke(Long memberId, UUID sessionId) {
        if (sessionId != null && members.findByIdAndDeletedAtIsNullForUpdate(memberId).isPresent()
                && sessions.lock(sessionId, memberId).isPresent()) {
            sessions.revoke(sessionId);
            tokens.deleteSession(sessionId);
        }
    }

    @Override
    public boolean deleteUnregistered(UUID sessionId, String token, UUID registrationVersion) {
        try {
            return sessions.deleteRegistration(sessionId, token, registrationVersion);
        } catch (DataAccessException exception) {
            throw new IllegalStateException("FCM registration cleanup failed");
        }
    }

    private void lockActiveMember(Long memberId) {
        var member = members.findByIdAndDeletedAtIsNullForUpdate(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
        if (member.getStatus() != MemberStatus.ACTIVE) {
            throw new MemberException(MemberErrorCode.SUSPENDED);
        }
    }

    private void requireSessionId(UUID sessionId) {
        if (sessionId == null) {
            throw new NotificationException(FcmSessionErrorCode.RELOGIN_REQUIRED);
        }
    }

    private void requireActiveSession(Long memberId, UUID sessionId) {
        if (sessions.lock(sessionId, memberId).filter(FcmSessionRepository.State::isActive).isEmpty()) {
            throw new NotificationException(FcmSessionErrorCode.SESSION_INACTIVE);
        }
    }
}
