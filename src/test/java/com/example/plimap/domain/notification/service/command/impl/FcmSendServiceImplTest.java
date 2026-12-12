package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.notification.service.command.FcmSendFailure;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.gson.Gson;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class FcmSendServiceImplTest {

    private final FirebaseMessaging messaging = mock(FirebaseMessaging.class);
    private final FcmSendServiceImpl service = new FcmSendServiceImpl(messaging);

    @Test
    void 단일_토큰에_제목_본문_데이터를_발송하고_FCM_수락_ID를_반환한다() throws Exception {
        // given
        when(messaging.send(any(Message.class))).thenReturn("projects/plimap/messages/123");

        // when
        String messageId = service.send("test-token", "제목", "본문", Map.of("pinId", "42"));

        // then
        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);
        verify(messaging).send(message.capture());
        assertThat(messageId).isEqualTo("projects/plimap/messages/123");
        String serialized = new Gson().toJson(message.getValue());
        assertThat(serialized).contains("test-token", "제목", "본문", "pinId", "42");
    }

    @Test
    void 주요_FCM_오류를_구분한다() throws Exception {
        // given
        for (MessagingErrorCode code : new MessagingErrorCode[]{
                MessagingErrorCode.UNREGISTERED, MessagingErrorCode.INVALID_ARGUMENT,
                MessagingErrorCode.UNAVAILABLE, MessagingErrorCode.QUOTA_EXCEEDED}) {
            FirebaseMessagingException failure = mock(FirebaseMessagingException.class);
            when(failure.getMessagingErrorCode()).thenReturn(code);
            when(messaging.send(any(Message.class))).thenThrow(failure);

            // when, then
            assertThatThrownBy(() -> service.send("test-token", "제목", "본문", Map.of()))
                    .isInstanceOfSatisfying(FcmSendFailure.class,
                            error -> {
                                assertThat(error.getReason().name()).isEqualTo(code.name());
                                assertThat(error.getCause()).isNull();
                            });
        }
    }
}
