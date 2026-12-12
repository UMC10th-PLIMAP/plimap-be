package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.event.MemberFollowedEvent;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushOutboxService;
import com.example.plimap.domain.notification.sse.NotificationEmitterRegistry;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.event.PinLikedEvent;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {"plimap.fcm.enabled=true", "plimap.fcm.outbox-enabled=true"})
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
class NotificationPushOutboxIntegrationTest {

    @Autowired private TransactionTemplate transactions;
    @Autowired private MemberRepository members;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ApplicationEventPublisher events;
    @Autowired private NotificationCommandService notifications;
    @Autowired private NotificationPushOutboxService outbox;
    @MockitoBean private FirebaseApp firebaseApp;
    @MockitoBean private FirebaseMessaging firebaseMessaging;
    @MockitoBean private NotificationEmitterRegistry sse;

    @Test
    void 좋아요와_팔로우_커밋은_인앱_알림과_후보를_함께_저장한다() {
        Long recipient = createMember();
        Long actor = createMember();
        Long pinId = createPin(recipient);
        PinLikedEvent like = new PinLikedEvent(pinId, recipient, actor);
        MemberFollowedEvent follow = new MemberFollowedEvent(actor, recipient);

        transactions.executeWithoutResult(status -> {
            events.publishEvent(like);
            events.publishEvent(follow);
            assertThat(candidateCount(like.eventId())).isZero();
        });
        transactions.executeWithoutResult(status -> events.publishEvent(follow));

        assertThat(jdbc.queryForList("""
                SELECT o.type
                  FROM notification_push_outbox o
                  JOIN notification n ON n.id = o.notification_id AND n.type = o.type
                 WHERE o.recipient_id = ? AND n.recipient_id = ?
                """, String.class, recipient, recipient)).containsExactlyInAnyOrder("PIN_LIKED", "FOLLOW");
        assertThat(candidateCount(follow.eventId())).isEqualTo(1);
        assertThat(notificationCount(recipient)).isEqualTo(2);
        verify(sse, times(2)).sendToMember(eq(recipient), eq("notification"), any());
        verifyNoInteractions(firebaseMessaging);
    }

    @Test
    void 원본_트랜잭션을_롤백하면_알림과_후보를_생성하지_않는다() {
        Long recipient = createMember();
        MemberFollowedEvent event = new MemberFollowedEvent(createMember(), recipient);

        transactions.executeWithoutResult(status -> {
            events.publishEvent(event);
            status.setRollbackOnly();
        });

        assertThat(candidateCount(event.eventId())).isZero();
        assertThat(notificationCount(recipient)).isZero();
        verify(sse, never()).sendToMember(eq(recipient), eq("notification"), any());
    }

    @Test
    void 후보_연결에_실패하면_저장한_인앱과_후보가_모두_롤백된다() {
        Long recipient = createMember();
        Long actor = createMember();
        UUID eventId = UUID.randomUUID();
        jdbc.execute("""
                ALTER TABLE notification_push_outbox ADD CONSTRAINT test_reject_notification_link
                CHECK (event_id <> '%s' OR notification_id IS NULL)
                """.formatted(eventId));
        try {
            assertThatThrownBy(() -> notifications.createFollowNotification(recipient, actor, eventId))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbc.execute("ALTER TABLE notification_push_outbox DROP CONSTRAINT test_reject_notification_link");
        }

        assertThat(candidateCount(eventId)).isZero();
        assertThat(notificationCount(recipient)).isZero();
        verify(sse, never()).sendToMember(eq(recipient), eq("notification"), any());
    }

    @Test
    void 동시_처리한_후보는_유일_제약으로_한_건만_커밋된다() throws Exception {
        Long recipient = createMember();
        UUID eventId = UUID.randomUUID();
        String key = "SUSPENSION:" + eventId + ":" + recipient;
        CountDownLatch candidateInserted = new CountDownLatch(1);
        CountDownLatch contenderStarted = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> transactions.execute(status -> {
                boolean inserted = outbox.enqueue(key, eventId, NotificationChannelPolicy.SUSPENSION,
                        recipient, null, null);
                candidateInserted.countDown();
                await(contenderStarted);
                return inserted;
            }));
            await(candidateInserted);
            var second = executor.submit(() -> transactions.execute(status -> {
                contenderStarted.countDown();
                return outbox.enqueue(key, eventId, NotificationChannelPolicy.SUSPENSION,
                        recipient, null, null);
            }));

            assertThat(first.get(10, TimeUnit.SECONDS)).isTrue();
            assertThat(second.get(10, TimeUnit.SECONDS)).isFalse();
        }
        assertThat(candidateCount(eventId)).isEqualTo(1);
        assertThat(notificationCount(recipient)).isZero();
    }

    @Test
    void 인앱_삭제는_후보를_보존하고_수신_회원_삭제는_후보를_정리한다() {
        Long recipient = createMember();
        UUID eventId = UUID.randomUUID();
        notifications.createFollowNotification(recipient, createMember(), eventId);

        jdbc.update("DELETE FROM notification WHERE recipient_id = ?", recipient);
        assertThat(candidateCount(eventId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT notification_id FROM notification_push_outbox WHERE event_id = ?", Long.class, eventId))
                .isNull();

        jdbc.update("DELETE FROM member WHERE id = ?", recipient);
        assertThat(candidateCount(eventId)).isZero();
    }

    private Long createMember() {
        return members.save(Member.builder()
                .nickname(UUID.randomUUID().toString().substring(0, 8)).name("테스트").build()).getId();
    }

    private Long createPin(Long memberId) {
        return transactions.execute(status -> {
            var geometry = new GeometryFactory(new PrecisionModel(), 4326);
            Place place = Place.createMapSelection("테스트 장소", "서울", null,
                    geometry.createPoint(new Coordinate(127.0, 37.0)));
            entityManager.persist(place);
            Track track = Track.create("YOUTUBE", UUID.randomUUID().toString(), "곡", "가수",
                    null, null, null, null);
            entityManager.persist(track);
            PlaceTrack placeTrack = PlaceTrack.create(place, track);
            entityManager.persist(placeTrack);
            Pin pin = Pin.builder().member(entityManager.getReference(Member.class, memberId))
                    .place(place).placeTrack(placeTrack).clipStartMs(0)
                    .introduction("테스트 PIN").isFeedPublic(true).build();
            entityManager.persist(pin);
            return pin.getId();
        });
    }

    private int notificationCount(Long recipientId) {
        return jdbc.queryForObject("SELECT count(*) FROM notification WHERE recipient_id = ?", Integer.class,
                recipientId);
    }

    private int candidateCount(UUID eventId) {
        return jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE event_id = ?", Integer.class,
                eventId);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }
}
