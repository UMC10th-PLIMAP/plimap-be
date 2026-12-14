package com.example.plimap.domain.notification.listener;

import com.example.plimap.domain.member.event.MemberFollowedEvent;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.pin.event.PinCreatedEvent;
import com.example.plimap.domain.pin.event.PinLikedEvent;
import com.example.plimap.domain.pin.exception.PinErrorCode;
import com.example.plimap.domain.pin.exception.PinException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class NotificationEventListenerTest {

    private final NotificationCommandService notificationCommandService = mock(NotificationCommandService.class);
    private final NotificationEventListener listener = new NotificationEventListener(notificationCommandService);

    @Test
    void 팔로우_이벤트를_받으면_팔로우_대상에게_알림을_생성한다() {
        // given
        MemberFollowedEvent event = new MemberFollowedEvent(1L, 2L);

        // when
        listener.handleMemberFollowed(event);

        // then
        verify(notificationCommandService).createFollowNotification(2L, 1L, event.eventId());
    }

    @Test
    void 핀_등록_이벤트를_받으면_팔로워_알림_생성을_요청한다() {
        // given
        PinCreatedEvent event = new PinCreatedEvent(100L, 1L);

        // when
        listener.handlePinCreated(event);

        // then
        verify(notificationCommandService).createPinCreatedNotifications(100L, 1L);
    }

    @Test
    void 좋아요_이벤트를_받으면_핀_주인에게_알림을_생성한다() {
        // given
        PinLikedEvent event = new PinLikedEvent(100L, 1L, 2L);

        // when
        listener.handlePinLiked(event);

        // then
        verify(notificationCommandService).createPinLikedNotification(1L, 2L, 100L, event.eventId());
    }

    @Test
    void 알림을_만들기_전에_핀이_삭제되면_예외_없이_건너뛴다() {
        // given
        PinLikedEvent event = new PinLikedEvent(100L, 1L, 2L);
        doThrow(new PinException(PinErrorCode.PIN_NOT_FOUND))
                .when(notificationCommandService).createPinLikedNotification(1L, 2L, 100L, event.eventId());

        // when & then
        assertThatCode(() -> listener.handlePinLiked(event)).doesNotThrowAnyException();
    }

    @Test
    void 알림_저장_직전에_회원이_탈퇴해_FK에_걸리면_예외_없이_건너뛴다() {
        // given
        MemberFollowedEvent event = new MemberFollowedEvent(1L, 2L);
        doThrow(new DataIntegrityViolationException("fk_notification_actor"))
                .when(notificationCommandService).createFollowNotification(2L, 1L, event.eventId());

        // when & then
        assertThatCode(() -> listener.handleMemberFollowed(event)).doesNotThrowAnyException();
    }

    @Test
    void 핀_등록_알림_저장_중_팔로워_탈퇴로_FK에_걸리면_다시_조회해_한_번_재시도한다() {
        // given
        doThrow(new DataIntegrityViolationException("fk_notification_recipient"))
                .doNothing()
                .when(notificationCommandService).createPinCreatedNotifications(100L, 1L);

        // when
        listener.handlePinCreated(new PinCreatedEvent(100L, 1L));

        // then
        verify(notificationCommandService, times(2)).createPinCreatedNotifications(100L, 1L);
    }

    @Test
    void 핀_등록_알림_재시도도_FK에_걸리면_예외_없이_건너뛴다() {
        // given
        doThrow(new DataIntegrityViolationException("fk_notification_recipient"))
                .when(notificationCommandService).createPinCreatedNotifications(100L, 1L);

        // when & then
        assertThatCode(() -> listener.handlePinCreated(new PinCreatedEvent(100L, 1L))).doesNotThrowAnyException();
        verify(notificationCommandService, times(2)).createPinCreatedNotifications(100L, 1L);
    }
}
