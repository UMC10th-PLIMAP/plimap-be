package com.example.plimap.domain.notification.service.query;

import com.example.plimap.domain.notification.dto.response.NotificationSettingsResponse;

public interface NotificationSettingsQueryService {
    NotificationSettingsResponse getSettings(Long memberId);
}
