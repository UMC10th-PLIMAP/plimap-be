package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.enums.NotificationChannelPolicy.Channel;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.notification.repository.NotificationPushOutboxRepository;
import com.example.plimap.domain.notification.repository.NotificationSettingsRepository;
import com.example.plimap.domain.notification.service.command.NotificationPushOutboxService;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationPushOutboxServiceTest {

    @Test
    void 기존_유형과_후속_유형의_채널을_판정한다() {
        assertThat(NotificationChannelPolicy.forInAppType(NotificationType.PIN_LIKED).getChannel())
                .isEqualTo(Channel.BOTH);
        assertThat(NotificationChannelPolicy.forInAppType(NotificationType.FOLLOW).getChannel())
                .isEqualTo(Channel.BOTH);
        assertThat(NotificationChannelPolicy.forInAppType(NotificationType.PIN_CREATED).getChannel())
                .isEqualTo(Channel.IN_APP);
        assertThat(NotificationChannelPolicy.WELCOME.getChannel()).isEqualTo(Channel.IN_APP);
        assertThat(NotificationChannelPolicy.SUSPENSION.getChannel()).isEqualTo(Channel.PUSH);
    }

    @Test
    void 두_설정이_모두_켜져야_푸시_후보를_저장할_수_있다() {
        var repository = mock(NotificationPushOutboxRepository.class);
        Clock clock = Clock.systemUTC();
        var settings = mock(NotificationSettingsRepository.class);
        var fcmDisabled = new NotificationPushOutboxService(repository, clock, settings, false, true);
        var outboxDisabled = new NotificationPushOutboxService(repository, clock, settings, true, false);
        var enabled = new NotificationPushOutboxService(repository, clock, settings, true, true);
        UUID eventId = UUID.randomUUID();

        assertThat(fcmDisabled.enqueue("key", eventId, NotificationChannelPolicy.FOLLOW, 1L, 2L, null)).isFalse();
        assertThat(outboxDisabled.enqueue("key", eventId, NotificationChannelPolicy.FOLLOW, 1L, 2L, null)).isFalse();
        assertThat(enabled.enqueue("key", eventId, NotificationChannelPolicy.PIN_CREATED, 1L, 2L, 3L)).isFalse();
        verifyNoInteractions(repository);
    }
}
