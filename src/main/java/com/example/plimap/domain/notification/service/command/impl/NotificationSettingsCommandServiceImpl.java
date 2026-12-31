package com.example.plimap.domain.notification.service.command.impl;

import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest;
import com.example.plimap.domain.notification.dto.response.NotificationSettingsResponse;
import com.example.plimap.domain.notification.repository.NotificationSettingsRepository;
import com.example.plimap.domain.notification.repository.NotificationSettingsRepository.Settings;
import com.example.plimap.domain.notification.service.command.NotificationSettingsCommandService;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationSettingsCommandServiceImpl implements NotificationSettingsCommandService {
    private final NotificationSettingsRepository repository;
    private final MemberInteractionLock memberInteractionLock;
    private final MemberQueryService members;

    @Override
    public NotificationSettingsResponse updateSettings(Long memberId, NotificationSettingsRequest request) {
        memberInteractionLock.lock(List.of(memberId));
        members.getActiveMember(memberId);
        Settings current = repository.find(memberId);
        boolean likes = request.likeAndSaveEnabled() == null ? current.likeAndSaveEnabled() : request.likeAndSaveEnabled();
        boolean follow = request.followEnabled() == null ? current.followEnabled() : request.followEnabled();
        boolean todaySong = request.todaySongReactionEnabled() == null
                ? current.todaySongReactionEnabled() : request.todaySongReactionEnabled();
        Instant now = repository.currentTime();
        Settings next = new Settings(likes, follow,
                !current.likeAndSaveEnabled() && likes ? now : current.likeAndSaveEnabledSince(),
                !current.followEnabled() && follow ? now : current.followEnabledSince(), todaySong,
                !current.todaySongReactionEnabled() && todaySong ? now : current.todaySongReactionEnabledSince());
        repository.save(memberId, next);
        return NotificationSettingsResponse.from(next);
    }
}
