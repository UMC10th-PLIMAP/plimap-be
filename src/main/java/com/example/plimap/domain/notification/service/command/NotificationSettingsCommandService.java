package com.example.plimap.domain.notification.service.command;

import com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest;
import com.example.plimap.domain.notification.dto.response.NotificationSettingsResponse;

public interface NotificationSettingsCommandService {
    NotificationSettingsResponse updateSettings(Long memberId, NotificationSettingsRequest request);
}
