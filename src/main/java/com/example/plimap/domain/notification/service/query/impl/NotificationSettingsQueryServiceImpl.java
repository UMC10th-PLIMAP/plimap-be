package com.example.plimap.domain.notification.service.query.impl;

import com.example.plimap.domain.notification.dto.response.NotificationSettingsResponse;
import com.example.plimap.domain.notification.repository.NotificationSettingsRepository;
import com.example.plimap.domain.notification.service.query.NotificationSettingsQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationSettingsQueryServiceImpl implements NotificationSettingsQueryService {
    private final NotificationSettingsRepository repository;

    @Override
    public NotificationSettingsResponse getSettings(Long memberId) {
        return NotificationSettingsResponse.from(repository.find(memberId));
    }
}
