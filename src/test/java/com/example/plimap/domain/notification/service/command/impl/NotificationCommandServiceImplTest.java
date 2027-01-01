package com.example.plimap.domain.notification.service.command.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.notification.dto.response.NotificationResponse;
import com.example.plimap.domain.notification.entity.Notification;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.notification.repository.NotificationRepository;
import com.example.plimap.domain.notification.service.command.NotificationPushOutboxService;
import com.example.plimap.domain.notification.service.command.TodaySongReactionNotificationService;
import com.example.plimap.domain.notification.sse.NotificationEmitterRegistry;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.notification.repository.NotificationLifecycleRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationCommandServiceImplTest {

    private final NotificationRepository notificationRepository = mock(NotificationRepository.class);
    private final MemberQueryService memberQueryService = mock(MemberQueryService.class);
    private final PinQueryService pinQueryService = mock(PinQueryService.class);
    private final NotificationEmitterRegistry notificationEmitterRegistry = mock(NotificationEmitterRegistry.class);
    private final ProfileImageStorage profileImageStorage = mock(ProfileImageStorage.class);
    private final NotificationLifecycleRepository lifecycle = mock(NotificationLifecycleRepository.class);
    private final TodaySongReactionNotificationService reactionNotifications =
            mock(TodaySongReactionNotificationService.class);
    private final com.example.plimap.domain.notification.repository.NotificationTimeRepository timeRepository =
            mock(com.example.plimap.domain.notification.repository.NotificationTimeRepository.class);

    @org.junit.jupiter.api.BeforeEach
    void DB시각을_설정한다() {
        when(timeRepository.currentTime()).thenAnswer(invocation -> Instant.now());
    }
    private final NotificationCommandServiceImpl notificationCommandService = new NotificationCommandServiceImpl(
            notificationRepository, memberQueryService, pinQueryService, notificationEmitterRegistry, profileImageStorage,
            mock(NotificationPushOutboxService.class), lifecycle, mock(MemberInteractionLock.class), timeRepository,
            reactionNotifications);

    @Test
    void 팔로우_알림을_생성하고_실시간으로_푸시한다() {
        // given
        Member recipient = mock(Member.class);
        Member actor = mock(Member.class);
        when(recipient.getId()).thenReturn(1L);
        when(memberQueryService.getMemberById(1L)).thenReturn(recipient);
        when(memberQueryService.getMemberById(2L)).thenReturn(actor);
        when(recipient.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(actor.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(notificationRepository.save(any())).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        // when
        UUID eventId = UUID.randomUUID();
        when(lifecycle.consumeFollow(1L, 2L, eventId)).thenReturn(Optional.of(Instant.now()));
        notificationCommandService.createFollowNotification(1L, 2L, eventId);

        // then
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        assertThat(captor.getValue().getType()).isEqualTo(NotificationType.FOLLOW);
        assertThat(captor.getValue().getRecipient()).isSameAs(recipient);
        assertThat(captor.getValue().getActor()).isSameAs(actor);
        assertThat(captor.getValue().getPin()).isNull();
        verify(notificationEmitterRegistry).sendToMember(eq(1L), eq("notification"), any());
    }

    @Test
    void 자기_자신을_대상으로_한_팔로우_알림은_생성하지_않는다() {
        // when
        notificationCommandService.createFollowNotification(1L, 1L, UUID.randomUUID());

        // then
        verify(notificationRepository, never()).save(any());
        verify(notificationEmitterRegistry, never()).sendToMember(any(), anyString(), any());
    }

    @Test
    void 핀_등록_알림을_팔로워_전원에게_생성하고_각각_푸시한다() {
        // given
        Pin pin = mock(Pin.class);
        Place place = mock(Place.class);
        PlaceTrack placeTrack = mock(PlaceTrack.class);
        Track track = mock(Track.class);
        Member author = mock(Member.class);
        Member follower1 = mock(Member.class);
        Member follower2 = mock(Member.class);
        when(follower1.getId()).thenReturn(10L);
        when(follower2.getId()).thenReturn(20L);
        when(pin.getId()).thenReturn(100L);
        when(pin.getPlace()).thenReturn(place);
        when(pin.getPlaceTrack()).thenReturn(placeTrack);
        when(placeTrack.getTrack()).thenReturn(track);
        when(place.getName()).thenReturn("여의도 한강공원");
        when(track.getAlbumImageUrl()).thenReturn("https://example.com/album.jpg");
        when(pinQueryService.getActivePin(100L)).thenReturn(pin);
        when(memberQueryService.getActiveMember(1L)).thenReturn(author);
        when(lifecycle.lockVisiblePin(100L)).thenReturn(true);
        when(memberQueryService.findAllFollowers(1L)).thenReturn(List.of(follower1, follower2));
        when(notificationRepository.saveAll(any())).thenAnswer(invocation -> {
            List<Notification> values = invocation.getArgument(0);
            values.forEach(this::persisted);
            return values;
        });

        // when
        notificationCommandService.createPinCreatedNotifications(100L, 1L);

        // then
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
        assertThat(captor.getValue())
                .allSatisfy(notification -> {
                    assertThat(notification.getType()).isEqualTo(NotificationType.PIN_CREATED);
                    assertThat(notification.getActor()).isSameAs(author);
                    assertThat(notification.getPin()).isSameAs(pin);
                });

        ArgumentCaptor<NotificationResponse.Item> itemCaptor = ArgumentCaptor.forClass(NotificationResponse.Item.class);
        verify(notificationEmitterRegistry).sendToMember(eq(10L), eq("notification"), itemCaptor.capture());
        verify(notificationEmitterRegistry).sendToMember(eq(20L), eq("notification"), itemCaptor.capture());
        assertThat(itemCaptor.getAllValues())
                .hasSize(2)
                .allSatisfy(item -> {
                    assertThat(item.pinId()).isEqualTo(100L);
                    assertThat(item.placeName()).isEqualTo("여의도 한강공원");
                    assertThat(item.albumImageUrl()).isEqualTo("https://example.com/album.jpg");
                });
    }

    @Test
    void 좋아요_알림을_생성하고_실시간으로_푸시한다() {
        // given
        Pin pin = mock(Pin.class);
        Place place = mock(Place.class);
        PlaceTrack placeTrack = mock(PlaceTrack.class);
        Track track = mock(Track.class);
        Member recipient = mock(Member.class);
        Member actor = mock(Member.class);
        when(recipient.getId()).thenReturn(1L);
        when(pin.getId()).thenReturn(100L);
        when(pin.getPlace()).thenReturn(place);
        when(pin.getPlaceTrack()).thenReturn(placeTrack);
        when(placeTrack.getTrack()).thenReturn(track);
        when(place.getName()).thenReturn("여의도 한강공원");
        when(track.getAlbumImageUrl()).thenReturn("https://example.com/album.jpg");
        when(pinQueryService.getActivePin(100L)).thenReturn(pin);
        when(memberQueryService.getMemberById(1L)).thenReturn(recipient);
        when(memberQueryService.getMemberById(2L)).thenReturn(actor);
        when(recipient.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(actor.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(notificationRepository.save(any())).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        UUID eventId = UUID.randomUUID();
        Instant likedAt = Instant.parse("2026-12-12T15:00:00Z");
        when(lifecycle.lockVisiblePin(100L)).thenReturn(true);
        when(lifecycle.consumeLike(100L, 2L, eventId)).thenReturn(Optional.of(likedAt));
        when(lifecycle.addLike(eq(1L), eq(2L), eq(100L), any(), eq(likedAt))).thenReturn(1000L);
        when(notificationRepository.findById(1000L)).thenReturn(Optional.of(
                persisted(Notification.create(recipient, actor, pin, NotificationType.PIN_LIKED))));

        // when
        notificationCommandService.createPinLikedNotification(1L, 2L, 100L, eventId);

        // then
        verify(lifecycle).addLike(1L, 2L, 100L, LocalDate.of(2026, 12, 13), likedAt);
        verify(notificationRepository).findById(1000L);

        ArgumentCaptor<NotificationResponse.Item> itemCaptor = ArgumentCaptor.forClass(NotificationResponse.Item.class);
        verify(notificationEmitterRegistry).sendToMember(eq(1L), eq("notification"), itemCaptor.capture());
        NotificationResponse.Item item = itemCaptor.getValue();
        assertThat(item.pinId()).isEqualTo(100L);
        assertThat(item.placeName()).isEqualTo("여의도 한강공원");
        assertThat(item.albumImageUrl()).isEqualTo("https://example.com/album.jpg");
    }

    @Test
    void 자신의_핀에_스스로_좋아요_눌러도_알림을_생성하지_않는다() {
        // when
        notificationCommandService.createPinLikedNotification(1L, 1L, 100L, UUID.randomUUID());

        // then
        verify(notificationRepository, never()).save(any());
        verify(notificationEmitterRegistry, never()).sendToMember(any(), anyString(), any());
    }

    @Test
    void 재팔로우_24시간_경계는_포함한다() {
        Instant unfollowedAt = Instant.parse("2026-12-12T03:00:00Z");
        Instant boundary = unfollowedAt.plusSeconds(86400);

        assertThat(NotificationCommandServiceImpl.withinRefollowWindow(unfollowedAt, boundary)).isTrue();
        assertThat(NotificationCommandServiceImpl.withinRefollowWindow(unfollowedAt, boundary.plusNanos(1000))).isFalse();
        assertThat(NotificationCommandServiceImpl.withinRefollowWindow(unfollowedAt, unfollowedAt.minusNanos(1000))).isFalse();
    }

    @Test
    void 회원_기준으로_알림을_전부_삭제한다() {
        // when
        notificationCommandService.deleteByMemberId(1L);

        // then
        var cleanup = org.mockito.Mockito.inOrder(reactionNotifications, notificationRepository);
        cleanup.verify(reactionNotifications).removeMemberContributions(1L);
        cleanup.verify(notificationRepository).deleteByMemberId(1L);
    }

    private Notification persisted(Notification notification) {
        org.springframework.test.util.ReflectionTestUtils.setField(notification, "createdAt", Instant.now());
        return notification;
    }
}
