package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository;
import com.example.plimap.domain.notification.service.command.*;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import java.time.Instant;
import java.time.ZoneId;
import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {"plimap.fcm.enabled=false", "plimap.fcm.worker-enabled=false"})
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
class NotificationPushWorkerIntegrationTest {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate transactions;
    @Autowired private NotificationPushDeliveryRepository repository;
    @Autowired private FcmSessionCommandService sessions;
    @Autowired private MemberRepository members;
    @Autowired private MemberCommandService memberCommands;
    @Autowired private EntityManager entityManager;
    @Autowired private NotificationSettingsCommandService settings;
    @Autowired private NotificationPushAdmissionCommandService admissions;
    @MockitoSpyBean private NotificationTimeRepository time;
    private FcmSendService sender;
    private NotificationPushWorker worker;
    private Long recipient;
    private Long actor;
    private Long outboxId;
    private UUID session;

    @BeforeEach
    void setup() {
        // 각 테스트의 수동 워커가 이전 테스트의 재시도 후보를 가져가지 않게 종료한다.
        jdbc.update("UPDATE notification_push_outbox SET status = 'CANCELLED' WHERE status = 'PENDING'");
        Instant noon = time.currentTime().atZone(ZoneId.of("Asia/Seoul")).toLocalDate()
                .atTime(12, 0).atZone(ZoneId.of("Asia/Seoul")).toInstant();
        doReturn(noon).when(time).currentTime();
        sender = mock(FcmSendService.class);
        worker = new NotificationPushWorker(repository, sender, sessions, transactions, admissions);
        recipient = member();
        actor = member();
        memberCommands.follow(actor, recipient);
        outboxId = jdbc.queryForObject("""
                INSERT INTO notification_push_outbox
                    (recipient_id, actor_id, type, event_id, deduplication_key,
                     available_at, expires_at, status, created_at, updated_at)
                VALUES (?, ?, 'FOLLOW', ?, ?, clock_timestamp(), clock_timestamp() + interval '1 day',
                        'PENDING', clock_timestamp(), clock_timestamp()) RETURNING id
                """, Long.class, recipient, actor, UUID.randomUUID(), UUID.randomUUID().toString());
        session = sessions.create(recipient, Duration.ofDays(14));
        sessions.register(recipient, session, "mock-worker-token-" + UUID.randomUUID());
    }

    @Test
    void 선점_트랜잭션이_열려있으면_두번째_워커는_잠긴_후보를_건너뛴다() throws Exception {
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> transactions.executeWithoutResult(tx -> {
                assertThat(repository.claim(UUID.randomUUID())).contains(outboxId);
                locked.countDown();
                try {
                    assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(exception);
                }
            }));
            try {
                assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
                var second = executor.submit(() -> { worker.poll(); return true; });
                assertThat(second.get(5, TimeUnit.SECONDS)).isTrue();
                verifyNoInteractions(sender);
            } finally {
                release.countDown();
            }
            first.get(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void 이전_워커의_늦은_실패가_새_워커의_성공을_덮어쓰지_않는다() throws Exception {
        CountDownLatch sending = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        when(sender.send(any(), any(), any(), any())).thenAnswer(call -> {
            if (calls.incrementAndGet() == 1) {
                sending.countDown();
                assertThat(release.await(15, TimeUnit.SECONDS)).isTrue();
                throw new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE);
            }
            return "accepted";
        });
        try (var executor = Executors.newSingleThreadExecutor()) {
            var old = executor.submit(worker::poll);
            try {
                assertThat(sending.await(10, TimeUnit.SECONDS)).isTrue();
                jdbc.update("UPDATE notification_push_outbox SET lease_until = clock_timestamp() - interval '1 second' WHERE id = ?", outboxId);
                worker.poll();
                assertThat(states()).containsExactly("ACCEPTED");
            } finally {
                release.countDown();
            }
            old.get(10, TimeUnit.SECONDS);
        }
        assertThat(states()).containsExactly("ACCEPTED");
        assertThat(status()).isEqualTo("COMPLETED");
        assertThat(attempts()).isEqualTo(2);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"CANCEL_ACCEPT", "EXPIRE_ACCEPT", "CANCEL_RETRY", "EXPIRE_RETRY"})
    void 취소_및_만료_정리가_진행중_발송의_수락_결과를_덮어쓰지_않는다(String scenario) throws Exception {
        CountDownLatch sending = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(sender.send(any(), any(), any(), any())).thenAnswer(call -> {
            sending.countDown();
            assertThat(release.await(15, TimeUnit.SECONDS)).isTrue();
            if (scenario.endsWith("RETRY")) { throw new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE); }
            return "accepted";
        });
        try (var executor = Executors.newSingleThreadExecutor()) {
            var active = executor.submit(worker::poll);
            try {
                assertThat(sending.await(10, TimeUnit.SECONDS)).isTrue();
                if (scenario.startsWith("CANCEL")) {
                    memberCommands.unfollow(actor, recipient);
                } else {
                    jdbc.update("UPDATE notification_push_outbox SET available_at = clock_timestamp() - interval '2 days', expires_at = clock_timestamp() - interval '1 day' WHERE id = ?", outboxId);
                }
                worker.poll();
                assertThat(states()).containsExactly("SENDING");
            } finally {
                release.countDown();
            }
            active.get(10, TimeUnit.SECONDS);
        }
        assertThat(states()).containsExactly(scenario.endsWith("RETRY") ? "CANCELLED" : "ACCEPTED");
        assertThat(status()).isEqualTo(scenario.startsWith("CANCEL") ? "CANCELLED" : "EXPIRED");
    }

    @Test
    void 서버가_지정한_시각_전에_재시도하지_않는다() {
        java.time.Instant retryAt = java.time.Instant.now().plusSeconds(300);
        when(sender.send(any(), any(), any(), any()))
                .thenThrow(new FcmSendFailure(FcmSendFailure.Reason.INTERNAL, retryAt));
        worker.poll();
        java.time.Instant scheduled = jdbc.queryForObject(
                "SELECT next_attempt_at FROM notification_push_delivery WHERE outbox_id = ?",
                java.time.OffsetDateTime.class, outboxId).toInstant();
        assertThat(scheduled).isAfterOrEqualTo(retryAt);
        worker.poll();
        verify(sender).send(any(), any(), any(), any());
    }

    @Test
    void 숫자형_RetryAfter는_DB_기준으로_대기시간을_적용한다() {
        Instant before = jdbc.queryForObject("SELECT clock_timestamp()", java.time.OffsetDateTime.class).toInstant();
        when(sender.send(any(), any(), any(), any()))
                .thenThrow(FcmSendFailure.withRetryDelay(FcmSendFailure.Reason.UNAVAILABLE, 120));

        worker.poll();

        Instant scheduled = jdbc.queryForObject("SELECT next_attempt_at FROM notification_push_delivery WHERE outbox_id = ?",
                java.time.OffsetDateTime.class, outboxId).toInstant();
        assertThat(scheduled).isAfterOrEqualTo(before.plusSeconds(120));
        worker.poll();
        verify(sender).send(any(), any(), any(), any());
    }

    @Test
    void 대량_만료_후보를_제한적으로_정리하고_유효_후보를_선점한다() {
        jdbc.update("""
                INSERT INTO notification_push_outbox
                    (recipient_id, actor_id, type, event_id, deduplication_key,
                     available_at, expires_at, status, created_at, updated_at)
                SELECT ?, ?, 'FOLLOW', gen_random_uuid(), gen_random_uuid()::text,
                    clock_timestamp() - interval '2 days', clock_timestamp() - interval '1 day',
                    'PENDING', clock_timestamp(), clock_timestamp() FROM generate_series(1, 250)
                """, recipient, actor);
        worker.poll();
        verify(sender).send(any(), any(), any(), any());
        assertThat(status()).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE recipient_id = ? AND status = 'EXPIRED'",
                Integer.class, recipient)).isEqualTo(100);
    }

    @Test
    void 잔여_임대가_부족하면_시도없이_반환하고_새_선점에서_이어간다() {
        UUID lease = UUID.randomUUID();
        transactions.executeWithoutResult(tx -> {
            assertThat(repository.claim(lease)).contains(outboxId);
            repository.createDeliveries(outboxId);
            jdbc.update("UPDATE notification_push_outbox SET lease_until = clock_timestamp() + interval '25 seconds' WHERE id = ?", outboxId);
            assertThat(repository.hasSendBudget(outboxId, lease)).isFalse();
            assertThat(attempts()).isZero();
            repository.finish(outboxId, lease);
        });
        assertThat(status()).isEqualTo("PENDING");
        assertThat(states()).containsExactly("PENDING");
        verifyNoInteractions(sender);
        worker.poll();
        assertThat(attempts()).isEqualTo(1);
        assertThat(states()).containsExactly("ACCEPTED");
    }

    @Test
    void 다중_디바이스에_트랜잭션_밖에서_한번씩_발송한다() {
        UUID another = sessions.create(recipient, Duration.ofDays(14));
        sessions.register(recipient, another, "mock-second-" + UUID.randomUUID());
        when(sender.send(any(), any(), any(), any())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return "accepted";
        });

        worker.poll();
        worker.poll();

        verify(sender, times(2)).send(any(), eq("PLIMAP"), any(), any());
        assertThat(states()).containsExactly("ACCEPTED", "ACCEPTED");
        assertThat(status()).isEqualTo("COMPLETED");
    }

    @Test
    void 동시_워커가_동일_후보를_중복_선점하지_않는다() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { start.await(); worker.poll(); return true; });
            var b = executor.submit(() -> { start.await(); worker.poll(); return true; });
            start.countDown();
            a.get(15, TimeUnit.SECONDS);
            b.get(15, TimeUnit.SECONDS);
        }
        verify(sender).send(any(), any(), any(), any());
        assertThat(states()).containsExactly("ACCEPTED");
    }

    @Test
    void 만료된_임대와_중단된_발송을_복구하고_중복_Delivery를_만들지_않는다() {
        UUID oldLease = UUID.randomUUID();
        Long delivery = transactions.execute(tx -> {
            assertThat(repository.claim(oldLease)).contains(outboxId);
            repository.createDeliveries(outboxId);
            return repository.dueDeliveries(outboxId).getFirst();
        });
        admissions.prepare(outboxId, delivery, oldLease);
        worker.poll();
        verifyNoInteractions(sender);
        jdbc.update("UPDATE notification_push_outbox SET lease_until = clock_timestamp() - interval '1 second' WHERE id = ?", outboxId);

        worker.poll();

        verify(sender).send(any(), any(), any(), any());
        assertThat(states()).containsExactly("ACCEPTED");
        assertThat(attempts()).isEqualTo(2);
        Boolean stillOwned = transactions.execute(tx -> repository.lockLease(outboxId, oldLease));
        assertThat(stillOwned).isFalse();
    }

    @Test
    void 일시_오류는_backoff_후_최대_세번까지만_시도한다() {
        when(sender.send(any(), any(), any(), any())).thenThrow(new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE));
        worker.poll();
        assertThat(states()).containsExactly("RETRY");
        worker.poll();
        verify(sender).send(any(), any(), any(), any());

        makeDue();
        worker.poll();
        makeDue();
        worker.poll();

        verify(sender, times(3)).send(any(), any(), any(), any());
        assertThat(attempts()).isEqualTo(3);
        assertThat(states()).containsExactly("FAILED");
    }

    @Test
    void 설정_OFF_후_ON이면_대기중_후보를_발송한다() {
        // when
        settings.updateSettings(recipient, new com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest(null, false, false));
        settings.updateSettings(recipient, new com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest(null, true, false));
        worker.poll();

        // then
        verify(sender).send(any(), any(), any(), any());
        assertThat(status()).isEqualTo("COMPLETED");
        assertThat(states()).containsExactly("ACCEPTED");
    }

    @Test
    void 재시도_전_OFF는_후보와_Delivery를_취소하고_시도를_늘리지_않는다() {
        // given
        when(sender.send(any(), any(), any(), any())).thenThrow(new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE));
        worker.poll();
        assertThat(states()).containsExactly("RETRY");

        // when
        settings.updateSettings(recipient, new com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest(null, false, false));
        makeDue();
        worker.poll();

        // then
        verify(sender).send(any(), any(), any(), any());
        assertThat(attempts()).isEqualTo(1);
        assertThat(states()).containsExactly("CANCELLED");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void 워커는_최초발송과_재시도_준비시_현재_수신설정을_재검증한다(boolean retry) {
        // given
        if (retry) {
            when(sender.send(any(), any(), any(), any())).thenThrow(new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE));
            worker.poll();
            makeDue();
        }
        jdbc.update("INSERT INTO notification_settings (member_id, follow_enabled) VALUES (?, false)", recipient);

        // when
        worker.poll();

        // then
        if (retry) {
            verify(sender).send(any(), any(), any(), any());
            assertThat(attempts()).isEqualTo(1);
        } else {
            verifyNoInteractions(sender);
        }
        assertThat(status()).isEqualTo("CANCELLED");
    }

    @Test
    void 발송중_OFF_전환이어도_이미_수락된_결과는_보존한다() {
        // given
        when(sender.send(any(), any(), any(), any())).thenAnswer(call -> {
            settings.updateSettings(recipient, new com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest(null, false, false));
            return "accepted";
        });

        // when
        worker.poll();

        // then
        assertThat(status()).isEqualTo("COMPLETED");
        assertThat(states()).containsExactly("ACCEPTED");
    }

    @Test
    void 잘못된_인자는_재시도하지_않는다() {
        when(sender.send(any(), any(), any(), any())).thenThrow(new FcmSendFailure(FcmSendFailure.Reason.INVALID_ARGUMENT));
        worker.poll();
        assertThat(states()).containsExactly("FAILED");
        assertThat(attempts()).isEqualTo(1);
    }

    @Test
    void 발송_중_등록이_갱신되면_UNREGISTERED로_새_토큰을_삭제하지_않는다() {
        String replacement = "mock-new-" + UUID.randomUUID();
        when(sender.send(any(), any(), any(), any())).thenAnswer(call -> {
            sessions.register(recipient, session, replacement);
            throw new FcmSendFailure(FcmSendFailure.Reason.UNREGISTERED);
        });
        worker.poll();
        assertThat(jdbc.queryForObject("SELECT token FROM device_token WHERE fcm_session_id = ?", String.class, session))
                .isEqualTo(replacement);
        assertThat(states()).containsExactly("FAILED");
    }

    @Test
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void 토큰_정리_실패에도_결과를_보존하고_다음_기기를_처리한다(
            org.springframework.boot.test.system.CapturedOutput output) {
        // given
        UUID another = sessions.create(recipient, Duration.ofDays(14));
        sessions.register(recipient, another, "mock-second-" + UUID.randomUUID());
        var failingCleanup = mock(FcmSessionCommandService.class);
        String sensitiveMessage = "mock-sensitive-cleanup-detail";
        doThrow(new IllegalStateException(sensitiveMessage)).when(failingCleanup)
                .deleteUnregistered(any(), any(), any());
        worker = new NotificationPushWorker(repository, sender, failingCleanup, transactions, admissions);
        when(sender.send(any(), any(), any(), any()))
                .thenThrow(new FcmSendFailure(FcmSendFailure.Reason.UNREGISTERED))
                .thenReturn("accepted");

        // when
        worker.poll();

        // then
        assertThat(states()).containsExactly("FAILED", "ACCEPTED");
        assertThat(status()).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("SELECT failure_reason FROM notification_push_delivery WHERE outbox_id = ? AND status = 'FAILED'",
                String.class, outboxId)).isEqualTo("UNREGISTERED");
        verify(sender, times(2)).send(any(), any(), any(), any());
        verify(failingCleanup).deleteUnregistered(any(), any(), any());
        assertThat(output.getOut()).contains("푸시 토큰 정리 실패.", "IllegalStateException")
                .doesNotContain(sensitiveMessage);
    }

    @Test
    void UNREGISTERED는_발송한_등록만_삭제한다() {
        when(sender.send(any(), any(), any(), any())).thenThrow(new FcmSendFailure(FcmSendFailure.Reason.UNREGISTERED));
        worker.poll();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM device_token WHERE fcm_session_id = ?", Integer.class, session))
                .isZero();
    }

    @Test
    void 언팔로우한_후보는_발송하지_않는다() {
        memberCommands.unfollow(actor, recipient);
        worker.poll();
        verifyNoInteractions(sender);
        assertThat(status()).isEqualTo("CANCELLED");
    }

    @Test
    void 원본_관계가_사라지면_후보가_남아도_발송하지_않는다() {
        jdbc.update("DELETE FROM member_follow WHERE follower_id = ? AND following_id = ?", actor, recipient);
        worker.poll();
        verifyNoInteractions(sender);
        assertThat(status()).isEqualTo("CANCELLED");
    }

    @Test
    void 후보_만료와_세션_폐기는_발송을_차단한다() {
        sessions.revoke(recipient, session);
        worker.poll();
        verifyNoInteractions(sender);
        assertThat(status()).isEqualTo("COMPLETED");
    }

    @Test
    void 만료된_후보는_발송하지_않는다() {
        jdbc.update("""
                UPDATE notification_push_outbox SET available_at = clock_timestamp() - interval '2 days',
                    expires_at = clock_timestamp() - interval '1 day' WHERE id = ?
                """, outboxId);
        worker.poll();
        verifyNoInteractions(sender);
        assertThat(status()).isEqualTo("EXPIRED");
    }

    @Test
    void 재시도_전에_토큰이_갱신되면_이전_Delivery를_취소한다() {
        when(sender.send(any(), any(), any(), any())).thenThrow(new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE));
        worker.poll();
        sessions.register(recipient, session, "mock-refresh-" + UUID.randomUUID());
        makeDue();
        worker.poll();
        verify(sender).send(any(), any(), any(), any());
        assertThat(states()).containsExactly("CANCELLED");
    }

    @Test
    void 차단한_후보는_발송하지_않는다() {
        memberCommands.block(recipient, actor);
        worker.poll();
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDED", "ACTOR_SUSPENDED", "WITHDRAWN", "SESSION_EXPIRED", "EXHAUSTED", "QUOTA"})
    void 상태_변경과_재시도_제한을_검증한다(String scenario) {
        switch (scenario) {
            case "SUSPENDED" -> jdbc.update("UPDATE member SET status = 'SUSPENDED' WHERE id = ?", recipient);
            case "ACTOR_SUSPENDED" -> jdbc.update("UPDATE member SET status = 'SUSPENDED' WHERE id = ?", actor);
            case "WITHDRAWN" -> jdbc.update("UPDATE member SET deleted_at = clock_timestamp() WHERE id = ?", recipient);
            case "SESSION_EXPIRED" -> jdbc.update("UPDATE fcm_session SET expires_at = clock_timestamp() - interval '1 day' WHERE id = ?", session);
            case "EXHAUSTED" -> {
                transactions.executeWithoutResult(tx -> {
                    repository.createDeliveries(outboxId);
                    jdbc.update("UPDATE notification_push_delivery SET attempts = 3, status = 'SENDING' WHERE outbox_id = ?", outboxId);
                });
            }
            case "QUOTA" -> when(sender.send(any(), any(), any(), any()))
                    .thenThrow(new FcmSendFailure(FcmSendFailure.Reason.QUOTA_EXCEEDED));
            default -> throw new AssertionError(scenario);
        }
        worker.poll();
        if (scenario.equals("QUOTA")) {
            assertThat(states()).containsExactly("RETRY");
            assertThat(jdbc.queryForObject("""
                    SELECT next_attempt_at > clock_timestamp() + interval '50 seconds'
                    FROM notification_push_delivery WHERE outbox_id = ?
                    """, Boolean.class, outboxId)).isTrue();
        } else {
            verifyNoInteractions(sender);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANCEL_LIKE", "HIDE_PIN", "DELETE_PIN"})
    void 좋아요와_핀의_현재_상태를_발송_직전에_확인한다(String scenario) {
        Long pinId = transactions.execute(tx -> {
            var geometry = new GeometryFactory(new PrecisionModel(), 4326);
            var place = Place.createMapSelection("장소", "서울", null,
                    geometry.createPoint(new Coordinate(127, 37)));
            entityManager.persist(place);
            var track = Track.create("YOUTUBE", UUID.randomUUID().toString(),
                    "곡", "가수", null, null, null, null);
            entityManager.persist(track);
            var placeTrack = PlaceTrack.create(place, track);
            entityManager.persist(placeTrack);
            var pin = Pin.builder()
                    .member(entityManager.getReference(Member.class, recipient)).place(place).placeTrack(placeTrack)
                    .clipStartMs(0).introduction("테스트").isFeedPublic(true).build();
            entityManager.persist(pin);
            entityManager.flush();
            return pin.getId();
        });
        jdbc.update("UPDATE notification_push_outbox SET type = 'PIN_LIKED', pin_id = ? WHERE id = ?", pinId, outboxId);
        jdbc.update("INSERT INTO pin_like (pin_id, member_id) VALUES (?, ?)", pinId, actor);
        switch (scenario) {
            case "CANCEL_LIKE" -> jdbc.update("DELETE FROM pin_like WHERE pin_id = ?", pinId);
            case "HIDE_PIN" -> jdbc.update("UPDATE pin SET report_count = 10 WHERE id = ?", pinId);
            case "DELETE_PIN" -> jdbc.update("UPDATE pin SET deleted_at = clock_timestamp() WHERE id = ?", pinId);
            default -> throw new AssertionError(scenario);
        }
        worker.poll();
        verifyNoInteractions(sender);
        assertThat(status()).isEqualTo("CANCELLED");
    }

    private Long member() {
        return members.save(Member.builder().name("테스트")
                .nickname(UUID.randomUUID().toString().substring(0, 8)).build()).getId();
    }

    private void makeDue() {
        jdbc.update("UPDATE notification_push_delivery SET next_attempt_at = clock_timestamp() - interval '1 second' WHERE outbox_id = ?", outboxId);
        jdbc.update("UPDATE notification_push_outbox SET available_at = clock_timestamp() - interval '1 second' WHERE id = ?", outboxId);
    }

    private List<String> states() {
        return jdbc.queryForList("SELECT status FROM notification_push_delivery WHERE outbox_id = ? ORDER BY id", String.class, outboxId);
    }

    private int attempts() {
        return jdbc.queryForObject("SELECT attempts FROM notification_push_delivery WHERE outbox_id = ?", Integer.class, outboxId);
    }

    private String status() {
        return jdbc.queryForObject("SELECT status FROM notification_push_outbox WHERE id = ?", String.class, outboxId);
    }
}
