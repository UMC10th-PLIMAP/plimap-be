package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.member.service.command.MemberWithdrawalCommandService;
import com.example.plimap.domain.notification.repository.NotificationPushAdmissionRepository;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository;
import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import com.example.plimap.domain.notification.service.NotificationPushAdmissionPolicy;
import com.example.plimap.domain.notification.service.command.*;
import com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.support.PostgisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {"plimap.fcm.enabled=false", "plimap.fcm.worker-enabled=false"})
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
class NotificationPushAdmissionIntegrationTest {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate transactions;
    @Autowired private MemberRepository members;
    @Autowired private MemberCommandService memberCommands;
    @Autowired private MemberWithdrawalCommandService withdrawals;
    @Autowired private FcmSessionCommandService sessions;
    @Autowired private NotificationPushAdmissionCommandService admissions;
    @Autowired private NotificationPushAdmissionRepository history;
    @Autowired private NotificationPushDeliveryRepository deliveries;
    @Autowired private NotificationSettingsCommandService settings;
    @Autowired private NotificationReadCommandService reads;
    @Autowired private NotificationPushAdmissionPolicy policy;
    @Autowired private EntityManager em;
    @MockitoSpyBean private NotificationTimeRepository time;

    private FcmSendService sender;
    private NotificationPushWorker worker;
    private Long recipient;
    private Long actor;
    private Long outbox;
    private UUID session;

    @BeforeEach
    void 준비한다() {
        jdbc.update("UPDATE notification_push_outbox SET status = 'CANCELLED' WHERE status = 'PENDING'");
        sender = mock(FcmSendService.class);
        Instant noon = time.currentTime().atZone(ZoneId.of("Asia/Seoul")).toLocalDate()
                .atTime(12, 0).atZone(ZoneId.of("Asia/Seoul")).toInstant();
        doReturn(noon).when(time).currentTime();
        worker = worker();
        recipient = member();
        actor = member();
        memberCommands.follow(actor, recipient);
        outbox = candidate(recipient, actor, null);
        session = sessions.create(recipient, Duration.ofDays(14));
        sessions.register(recipient, session, "mock-admission-" + UUID.randomUUID());
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 9, 10})
    void 일일_9건_10건까지_허용하고_11번째는_시도없이_종료한다(int alreadyUsed) {
        // given
        seed(alreadyUsed, policy.quotaDate(time.currentTime()));
        // when
        worker.poll();
        worker.poll();
        // then
        assertThat(count()).isEqualTo(alreadyUsed + (alreadyUsed < 10 ? 1 : 0));
        if (alreadyUsed < 10) {
            verify(sender).send(any(), any(), any(), any());
        } else {
            verifyNoInteractions(sender);
            assertThat(blockReason(outbox)).isEqualTo("DAILY_LIMIT");
            assertThat(jdbc.queryForObject("SELECT status FROM notification_push_outbox WHERE id = ?", String.class, outbox))
                    .isEqualTo("CANCELLED");
            assertThat(attempts(outbox)).isZero();
            var nextClaim = transactions.execute(tx -> deliveries.claim(UUID.randomUUID()));
            assertThat(nextClaim).isEmpty();
        }
    }

    @Test
    void 여러_기기와_같은날_재시도는_할당_하나를_공유하고_HTTP중_트랜잭션이_없다() {
        // given
        UUID another = sessions.create(recipient, Duration.ofDays(14));
        sessions.register(recipient, another, "mock-another-" + UUID.randomUUID());
        when(sender.send(any(), any(), any(), any())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(count()).isEqualTo(1); // 별도 DB 조회에서도 이미 커밋된 할당이 보인다.
            throw new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE);
        });
        // when
        worker.poll();
        makeDue();
        worker.poll();
        // then
        assertThat(count()).isEqualTo(1);
        verify(sender, times(4)).send(any(), any(), any(), any());
        assertThat(attempts(outbox)).isEqualTo(4);
    }

    @ParameterizedTest
    @ValueSource(strings = {"FOLLOW", "PIN_LIKED"})
    void KST_자정을_넘긴_재시도는_새날짜에_한번만_집계하고_PIN슬롯은_연장하지_않는다(String type) {
        // given: DB 시각 조회 경계만 고정하고 실제 PG 저장/트랜잭션을 검증한다.
        if (type.equals("PIN_LIKED")) {
            makeLike(outbox, pin(recipient));
        }
        Instant beforeMidnight = policy.quotaDate(time.currentTime()).atTime(20, 59, 59)
                .atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant();
        jdbc.update("UPDATE notification_push_outbox SET expires_at = clock_timestamp() + interval '2 days' WHERE id = ?", outbox);
        doReturn(beforeMidnight).when(time).currentTime();
        when(sender.send(any(), any(), any(), any())).thenThrow(new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE));
        worker.poll();
        // when
        doReturn(beforeMidnight.plusSeconds(39601)).when(time).currentTime();
        makeDue();
        worker.poll();
        makeDue();
        worker.poll();
        // then
        assertThat(count()).isEqualTo(2);
        assertThat(history.count(recipient, policy.quotaDate(beforeMidnight))).isEqualTo(1);
        assertThat(history.count(recipient, policy.quotaDate(beforeMidnight.plusSeconds(39601)))).isEqualTo(1);
        assertThat(attempts(outbox)).isEqualTo(3);
        if (type.equals("PIN_LIKED")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_pin_gate WHERE member_id = ?",
                    Long.class, recipient)).isZero();
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1})
    void 동일_PIN은_60분_직전_차단하고_경계부터_허용한다(long micros) {
        // given
        Long pin = pin(recipient);
        makeLike(outbox, pin);
        worker.poll();
        Instant next = history.findPinNextAllowedAt(recipient, pin).orElseThrow();
        doReturn(next.plusNanos(micros * 1000)).when(time).currentTime();
        Long second = candidate(recipient, actor, pin);
        // when
        worker.poll();
        // then
        assertThat(count()).isEqualTo(micros < 0 ? 1 : 2);
        verify(sender, times(micros < 0 ? 1 : 2)).send(any(), any(), any(), any());
        assertThat(attempts(second)).isEqualTo(micros < 0 ? 0 : 1);
        if (micros < 0) {
            assertThat(blockReason(second)).isEqualTo("PIN_HOURLY_LIMIT");
        }
    }

    @Test
    void 다른_PIN과_다른_회원의_제한은_독립적이다() {
        // given
        makeLike(outbox, pin(recipient));
        worker.poll();
        candidate(recipient, actor, pin(recipient));
        // when
        worker.poll();
        Long other = member();
        memberCommands.follow(actor, other);
        UUID otherSession = sessions.create(other, Duration.ofDays(14));
        sessions.register(other, otherSession, "mock-other-member-" + UUID.randomUUID());
        candidate(other, actor, null);
        worker.poll();
        // then
        assertThat(count()).isEqualTo(2);
        assertThat(history.count(other, policy.quotaDate(time.currentTime()))).isEqualTo(1);
        verify(sender, times(3)).send(any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DAILY", "PIN"})
    void 별도_트랜잭션의_마지막_일일슬롯과_동일PIN_경합은_회원락으로_직렬화한다(String kind) throws Exception {
        // given
        Long pin = kind.equals("PIN") ? pin(recipient) : null;
        if (pin != null) { makeLike(outbox, pin); }
        if (kind.equals("DAILY")) { seed(9, policy.quotaDate(time.currentTime())); }
        Long second = candidate(recipient, actor, pin);
        UUID firstLease = UUID.randomUUID();
        UUID secondLease = UUID.randomUUID();
        Long firstDelivery = initialize(outbox, firstLease);
        Long secondDelivery = initialize(second, secondLease);
        var blockerPid = new CompletableFuture<Integer>();
        var waiterPid = new CompletableFuture<Integer>();
        CountDownLatch release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> transactions.executeWithoutResult(tx -> {
                assertThat(admissions.prepare(outbox, firstDelivery, firstLease)).isNotNull();
                blockerPid.complete(backendPid());
                await(release);
            }));
            try {
                int blocker = blockerPid.get(10, TimeUnit.SECONDS);
                var competing = executor.submit(() -> transactions.execute(tx -> {
                    setLockTimeout();
                    waiterPid.complete(backendPid());
                    return admissions.prepare(second, secondDelivery, secondLease);
                }));
                awaitMemberLock(waiterPid.get(10, TimeUnit.SECONDS), blocker);
                // when
                release.countDown();
                first.get(10, TimeUnit.SECONDS);
                // then
                assertThat(competing.get(10, TimeUnit.SECONDS)).isNull();
            } finally {
                release.countDown();
            }
        }
        assertThat(count()).isEqualTo(kind.equals("DAILY") ? 10 : 1);
        assertThat(attempts(second)).isZero();
    }

    @Test
    void 발송준비가_롤백되면_할당_PIN슬롯_시도횟수가_함께_롤백된다() {
        // given
        makeLike(outbox, pin(recipient));
        UUID lease = UUID.randomUUID();
        Long delivery = initialize(outbox, lease);
        // when
        transactions.executeWithoutResult(tx -> {
            assertThat(admissions.prepare(outbox, delivery, lease)).isNotNull();
            tx.setRollbackOnly();
        });
        // then
        assertThat(count()).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_pin_gate WHERE member_id = ?", Long.class, recipient)).isZero();
        assertThat(attempts(outbox)).isZero();
        assertThat(admissions.prepare(outbox, delivery, lease)).isNotNull();
        assertThat(count()).isEqualTo(1);
    }

    @Test
    void 할당후_중단되어도_재선점은_기존_할당을_재사용한다() {
        // given
        UUID lease = UUID.randomUUID();
        Long delivery = initialize(outbox, lease);
        admissions.prepare(outbox, delivery, lease);
        jdbc.update("UPDATE notification_push_outbox SET lease_until = clock_timestamp() - interval '1 second' WHERE id = ?", outbox);
        // when
        worker.poll();
        // then
        assertThat(count()).isEqualTo(1);
        assertThat(attempts(outbox)).isEqualTo(2);
        verify(sender).send(any(), any(), any(), any());
    }

    @Test
    void 같은_Outbox의_다른_기기를_동시에_준비해도_할당은_하나다() throws Exception {
        // given
        UUID another = sessions.create(recipient, Duration.ofDays(14));
        sessions.register(recipient, another, "mock-parallel-device-" + UUID.randomUUID());
        UUID lease = UUID.randomUUID();
        initialize(outbox, lease);
        List<Long> ids = deliveries.dueDeliveries(outbox);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> { await(start); return admissions.prepare(outbox, ids.get(0), lease); });
            var second = executor.submit(() -> { await(start); return admissions.prepare(outbox, ids.get(1), lease); });
            // when
            start.countDown();
            // then
            assertThat(first.get(10, TimeUnit.SECONDS)).isNotNull();
            assertThat(second.get(10, TimeUnit.SECONDS)).isNotNull();
        }
        assertThat(count()).isEqualTo(1);
        assertThat(attempts(outbox)).isEqualTo(2);
    }

    @Test
    void 한도초과로_종료된_후보도_OFF후_ON으로_되살아나지_않는다() {
        // given
        seed(10, policy.quotaDate(time.currentTime()));
        worker.poll();
        assertThat(blockReason(outbox)).isEqualTo("DAILY_LIMIT");
        // when
        settings.updateSettings(recipient, new NotificationSettingsRequest(null, false, false));
        settings.updateSettings(recipient, new NotificationSettingsRequest(null, true, false));
        worker.poll();
        // then
        assertThat(jdbc.queryForObject("SELECT status FROM notification_push_outbox WHERE id = ?", String.class, outbox))
                .isEqualTo("CANCELLED");
        assertThat(count()).isEqualTo(10);
        assertThat(attempts(outbox)).isZero();
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @ValueSource(strings = {"NO_DEVICE", "OFF", "NO_RELATION", "REGISTRATION_CHANGED", "EXHAUSTED", "SHORT_LEASE"})
    void 실제_발송불가_Delivery는_집계하지_않는다(String reason) {
        // given
        switch (reason) {
            case "NO_DEVICE" -> sessions.revoke(recipient, session);
            case "OFF" -> settings.updateSettings(recipient, new NotificationSettingsRequest(null, false, false));
            case "NO_RELATION" -> jdbc.update("DELETE FROM member_follow WHERE follower_id = ? AND following_id = ?", actor, recipient);
            case "REGISTRATION_CHANGED", "EXHAUSTED", "SHORT_LEASE" -> {
                UUID lease = UUID.randomUUID();
                Long delivery = initialize(outbox, lease);
                if (reason.equals("REGISTRATION_CHANGED")) {
                    sessions.register(recipient, session, "mock-refreshed-" + UUID.randomUUID());
                } else if (reason.equals("EXHAUSTED")) {
                    jdbc.update("UPDATE notification_push_delivery SET attempts = 3 WHERE id = ?", delivery);
                } else {
                    jdbc.update("UPDATE notification_push_outbox SET lease_until = clock_timestamp() + interval '25 seconds' WHERE id = ?", outbox);
                }
                assertThat(admissions.prepare(outbox, delivery, lease)).isNull();
            }
            default -> throw new AssertionError(reason);
        }
        // when
        worker.poll();
        // then
        verifyNoInteractions(sender);
        assertThat(count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"UNREGISTERED", "UNAVAILABLE", "OTHER"})
    void 발송실패와_불확실한_결과에도_이미_사용한_할당을_보존한다(String reason) {
        // given
        if (reason.equals("OTHER")) {
            when(sender.send(any(), any(), any(), any())).thenThrow(new IllegalStateException("mock-only"));
        } else {
            when(sender.send(any(), any(), any(), any())).thenThrow(new FcmSendFailure(FcmSendFailure.Reason.valueOf(reason)));
        }
        // when
        worker.poll();
        // then
        assertThat(count()).isEqualTo(1);
        assertThat(attempts(outbox)).isEqualTo(1);
    }

    @Test
    void 발송_정책과_이력은_동일한_DB_기준시각을_사용한다() {
        // given
        Instant before = time.currentTime();
        // when
        worker.poll();
        Instant after = time.currentTime();
        // then
        Instant stored = jdbc.queryForObject("SELECT admitted_at FROM notification_push_admission WHERE member_id = ?",
                OffsetDateTime.class, recipient).toInstant();
        assertThat(stored).isBetween(before, after);
        assertThat(history.count(recipient, policy.quotaDate(stored))).isEqualTo(1);
    }

    @Test
    void 알림_PIN_Outbox_삭제는_이력을_보존하고_회원_물리삭제는_정리한다() {
        // given
        Long pin = pin(recipient);
        makeLike(outbox, pin);
        Long notification = jdbc.queryForObject("""
                INSERT INTO notification (recipient_id, actor_id, pin_id, type)
                VALUES (?, ?, ?, 'PIN_LIKED') RETURNING id
                """, Long.class, recipient, actor, pin);
        jdbc.update("UPDATE notification_push_outbox SET notification_id = ? WHERE id = ?", notification, outbox);
        worker.poll();
        // when / then
        jdbc.update("DELETE FROM notification WHERE id = ?", notification);
        assertThat(count()).isEqualTo(1);
        jdbc.update("DELETE FROM pin WHERE id = ?", pin);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE id = ?", Long.class, outbox)).isZero();
        assertThat(count()).isEqualTo(1);
        assertThat(history.findPinNextAllowedAt(recipient, pin)).isPresent();
        withdrawals.withdrawByPenalty(recipient);
        assertThat(count()).isZero();
        assertThat(history.findPinNextAllowedAt(recipient, pin)).isEmpty();
    }

    @Test
    void 이력정리는_진행중_할당과_갱신된_PIN슬롯을_삭제하지_않는다() {
        // given
        Instant now = time.currentTime();
        history.insert(recipient, outbox, policy.quotaDate(now).minusDays(31), now.minus(Duration.ofDays(31)));
        history.insert(recipient, outbox, policy.quotaDate(now), now);
        Long pin = pin(recipient);
        history.savePinGate(recipient, pin, outbox, now.minusSeconds(1));
        var stale = history.findExpiredGates(now).stream().filter(k -> k.memberId().equals(recipient)).findFirst().orElseThrow();
        history.savePinGate(recipient, pin, outbox, now.plusSeconds(3600));
        history.deleteGate(stale, now);
        // when / then
        admissions.deleteExpiredHistoryBatch();
        assertThat(count()).isEqualTo(2);
        assertThat(history.findPinNextAllowedAt(recipient, pin)).contains(now.plusSeconds(3600));
        jdbc.update("DELETE FROM notification_push_outbox WHERE id = ?", outbox);
        admissions.deleteExpiredHistoryBatch();
        assertThat(count()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANCEL", "WITHDRAW"})
    void 회원락_대기중_Outbox를_선점한_락으로_취소나_탈퇴를_막지_않는다(String operation) throws Exception {
        // given
        UUID lease = UUID.randomUUID();
        Long delivery = initialize(outbox, lease);
        var waiterPid = new CompletableFuture<Integer>();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = new java.util.concurrent.atomic.AtomicReference<
                    java.util.concurrent.Future<NotificationPushDeliveryRepository.Attempt>>();
            transactions.executeWithoutResult(tx -> {
                setLockTimeout();
                jdbc.queryForObject("SELECT id FROM member WHERE id = ? FOR NO KEY UPDATE", Long.class, recipient);
                int blocker = backendPid();
                pending.set(executor.submit(() -> transactions.execute(waitingTx -> {
                    setLockTimeout();
                    waiterPid.complete(backendPid());
                    return admissions.prepare(outbox, delivery, lease);
                })));
                awaitMemberLock(waiterPid.orTimeout(5, TimeUnit.SECONDS).join(), blocker);
                // when: Worker가 Outbox부터 잠갔다면 여기서 역순 잠금이 발생한다.
                if (operation.equals("WITHDRAW")) {
                    withdrawals.withdrawByPenalty(recipient);
                } else {
                    jdbc.update("UPDATE notification_push_outbox SET status = 'CANCELLED' WHERE id = ?", outbox);
                }
            });
            // then
            assertThat(pending.get().get(10, TimeUnit.SECONDS)).isNull();
        }
        assertThat(count()).isZero();
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "FOLLOW, FUTURE", "FOLLOW, DUE", "FOLLOW, EXPIRED",
        "NIGHT_DIGEST, FUTURE", "NIGHT_DIGEST, DUE", "NIGHT_DIGEST, EXPIRED"
    })
    void 실제_DB시각으로_발송_창이_열린_Outbox만_선점한다(String type, String window) {
        // given
        Long candidateId = outbox;
        if (type.equals("NIGHT_DIGEST")) {
            doReturn(tonight()).when(time).currentTime();
            attachFollowNotice(outbox, actor);
            routeNight(outbox);
            candidateId = digestId();
        }
        jdbc.update("""
                UPDATE notification_push_outbox
                SET available_at = clock_timestamp() + (? * interval '1 minute'),
                    expires_at = clock_timestamp() + (? * interval '1 minute')
                WHERE id = ?
                """, window.equals("FUTURE") ? 1 : -2, window.equals("EXPIRED") ? -1 : 2, candidateId);
        UUID lease = UUID.randomUUID();

        // when
        var claimed = transactions.execute(tx -> deliveries.claim(lease));

        // then
        if (window.equals("DUE")) {
            assertThat(claimed).contains(candidateId);
        } else {
            assertThat(claimed).isEmpty();
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void 동일_PIN_좋아요_다섯건은_한건으로_묶고_팔로우를_개별_집계한다(int followers) {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        Long pin = pin(recipient);
        makeLike(outbox, pin);
        Long notice = attachLikeNotice(outbox, pin, actor);
        routeNight(outbox);
        for (int i = 0; i < 4; i++) {
            Long liker = member();
            jdbc.update("INSERT INTO pin_like (pin_id, member_id) VALUES (?, ?)", pin, liker);
            Long child = candidate(recipient, liker, pin);
            jdbc.update("UPDATE notification_push_outbox SET notification_id = ? WHERE id = ?", notice, child);
            routeNight(child);
        }
        for (int i = 0; i < followers; i++) {
            routeNight(newFollow());
        }
        Long parent = digestId();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE digest_parent_id = ?",
                Long.class, parent)).isEqualTo(5 + followers);
        // when
        openDigest(parent, night, 0);
        jdbc.update("UPDATE notification_push_outbox SET available_at = clock_timestamp() - interval '2 seconds' WHERE digest_parent_id = ?", parent);
        worker.poll();
        // then
        if (followers == 0) {
            verify(sender).send(any(), eq("PLIMAP"), org.mockito.ArgumentMatchers.endsWith("님이 내 핀을 좋아해요. 🎵"),
                    argThat(data -> "PIN_LIKED".equals(data.get("type")) && "PIN_DETAIL".equals(data.get("landing"))
                            && pin.toString().equals(data.get("pinId")) && parent.toString().equals(data.get("pushId"))));
        } else {
            verify(sender).send(any(), eq("PLIMAP"), eq("밤사이 새 소식 " + (1 + followers) + "개가 도착했어요."),
                    argThat(data -> "NIGHT_DIGEST".equals(data.get("type"))
                            && "NOTIFICATION_LIST".equals(data.get("landing"))
                            && Integer.toString(1 + followers).equals(data.get("count"))));
        }
        assertThat(count()).isEqualTo(1);
        assertThat(history.findPinNextAllowedAt(recipient, pin)).isEmpty();
        assertThat(attempts(outbox)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"READ", "READ_ALL", "OFF", "UNFOLLOW", "MISSING", "BLOCK"})
    void 읽음_OFF_관계취소_차단_참조유실은_묶음에서도_발송하지_않는다(String reason) {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        attachFollowNotice(outbox, actor);
        routeNight(outbox);
        Long parent = digestId();
        switch (reason) {
            case "READ_ALL" -> { }
            case "READ" -> jdbc.update("UPDATE notification SET read_at = clock_timestamp() WHERE recipient_id = ?", recipient);
            case "OFF" -> settings.updateSettings(recipient, new NotificationSettingsRequest(null, false, false));
            case "UNFOLLOW" -> memberCommands.unfollow(actor, recipient);
            case "MISSING" -> jdbc.update("DELETE FROM notification WHERE recipient_id = ?", recipient);
            case "BLOCK" -> memberCommands.block(recipient, actor);
            default -> throw new AssertionError(reason);
        }
        // when
        openDigest(parent, night, 0);
        if (reason.equals("READ_ALL")) {
            reads.markAllRead(recipient);
        }
        worker.poll();
        // then
        verifyNoInteractions(sender);
        assertThat(count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 7199, 7200})
    void 아침_묶음은_08시부터_10시_직전까지만_발송한다(long fromRelease) {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        attachFollowNotice(outbox, actor);
        routeNight(outbox);
        Long parent = digestId();
        // when
        openDigest(parent, night, fromRelease);
        worker.poll();
        // then
        if (fromRelease < 0 || fromRelease >= 7200) {
            verifyNoInteractions(sender);
            assertThat(count()).isZero();
        } else {
            verify(sender).send(any(), any(), any(), argThat(data -> "MEMBER_FEED".equals(data.get("landing"))));
            assertThat(count()).isEqualTo(1);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"COMPLETED", "EXPIRED", "CANCELLED"})
    void 마감_이후_워커가_묶음_원본을_부모의_종료_상태로_처리한다(String terminalStatus) {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        attachFollowNotice(outbox, actor);
        routeNight(outbox);
        Long parent = digestId();
        openDigest(parent, night, 7199);
        Instant beforeDeadline = time.currentTime();
        if (terminalStatus.equals("COMPLETED")) {
            worker.poll();
        } else if (terminalStatus.equals("CANCELLED")) {
            jdbc.update("UPDATE notification_push_outbox SET status = 'CANCELLED' WHERE id = ?", parent);
        }
        assertThat(jdbc.queryForObject("SELECT status FROM notification_push_outbox WHERE id = ?", String.class, outbox))
                .isEqualTo("PENDING");
        jdbc.update("""
                UPDATE notification_push_outbox
                SET available_at = clock_timestamp() - interval '2 hours',
                    expires_at = clock_timestamp() - interval '1 second'
                WHERE id = ? OR digest_parent_id = ?
                """, parent, parent);

        // when
        doReturn(beforeDeadline.plusSeconds(2)).when(time).currentTime();
        worker.poll();
        worker.poll();

        // then
        assertThat(jdbc.queryForList("""
                SELECT status FROM notification_push_outbox WHERE id IN (?, ?)
                """, String.class, parent, outbox)).containsExactlyInAnyOrder(terminalStatus, terminalStatus);
        verify(sender, times(terminalStatus.equals("COMPLETED") ? 1 : 0)).send(any(), any(), any(), any());
        assertThat(attempts(outbox)).isZero();
    }

    @Test
    void 묶음구성_확정후_읽음이_바뀌면_남은_기기의_payload만_다시_계산한다() {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        attachFollowNotice(outbox, actor);
        routeNight(outbox);
        Long second = newFollow();
        routeNight(second);
        Long parent = digestId();
        UUID another = sessions.create(recipient, Duration.ofDays(14));
        sessions.register(recipient, another, "mock-digest-device-" + UUID.randomUUID());
        var observed = new java.util.ArrayList<String>();
        when(sender.send(any(), any(), any(), any())).thenAnswer(call -> {
            java.util.Map<String, String> data = call.getArgument(3);
            observed.add(data.get("type"));
            jdbc.update("UPDATE notification SET read_at = clock_timestamp() WHERE id = "
                    + "(SELECT notification_id FROM notification_push_outbox WHERE id = ?)", second);
            return "accepted";
        });
        // when
        openDigest(parent, night, 0);
        worker.poll();
        // then
        assertThat(observed).containsExactly("NIGHT_DIGEST", "FOLLOW");
        assertThat(count()).isEqualTo(1);
        assertThat(attempts(parent)).isEqualTo(2);
    }

    @Test
    void 발송시도_후_야간진입은_원본_및_시도수명과_재시도를_보존한다() {
        // given
        Instant night = tonight();
        when(sender.send(any(), any(), any(), any())).thenThrow(new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE));
        worker.poll();
        makeDue();
        OffsetDateTime originalExpiry = jdbc.queryForObject("SELECT expires_at FROM notification_push_outbox WHERE id = ?",
                OffsetDateTime.class, outbox);
        doReturn(night).when(time).currentTime();
        // when
        worker.poll();
        // then
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE recipient_id = ? AND type = 'NIGHT_DIGEST'",
                Long.class, recipient)).isZero();
        assertThat(jdbc.queryForObject("SELECT expires_at FROM notification_push_outbox WHERE id = ?",
                OffsetDateTime.class, outbox)).isEqualTo(originalExpiry);
        assertThat(count()).isEqualTo(1);
        assertThat(attempts(outbox)).isEqualTo(1);
        verify(sender).send(any(), any(), any(), any());
    }

    @Test
    void 동시에_보류되는_원본은_같은_부모에_한번씩_연결된다() throws Exception {
        // given
        doReturn(tonight()).when(time).currentTime();
        Long second = newFollow();
        UUID firstLease = lease(outbox);
        UUID secondLease = lease(second);
        // when
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> admissions.route(outbox, firstLease));
            var next = executor.submit(() -> admissions.route(second, secondLease));
            assertThat(first.get(10, TimeUnit.SECONDS)).isFalse();
            assertThat(next.get(10, TimeUnit.SECONDS)).isFalse();
        }
        // then
        Long parent = digestId();
        assertThat(jdbc.queryForList("SELECT id FROM notification_push_outbox WHERE digest_parent_id = ?",
                Long.class, parent)).containsExactlyInAnyOrder(outbox, second);
        assertThat(admissions.route(outbox, firstLease)).isFalse();
        assertThat(count()).isZero();
    }

    @Test
    void 서로다른_PIN과_두번째_기기의_재시도도_묶음_한건만_집계한다() {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        Long firstPin = pin(recipient);
        makeLike(outbox, firstPin);
        attachLikeNotice(outbox, firstPin, actor);
        routeNight(outbox);
        Long secondPin = pin(recipient);
        Long second = candidate(recipient, actor, secondPin);
        attachLikeNotice(second, secondPin, actor);
        routeNight(second);
        Long parent = digestId();
        UUID another = sessions.create(recipient, Duration.ofDays(14));
        sessions.register(recipient, another, "mock-retry-digest-" + UUID.randomUUID());
        when(sender.send(any(), any(), any(), any()))
                .thenReturn("accepted")
                .thenThrow(new FcmSendFailure(FcmSendFailure.Reason.UNAVAILABLE))
                .thenReturn("accepted");
        // when
        openDigest(parent, night, 0);
        worker.poll();
        jdbc.update("UPDATE notification_push_delivery SET next_attempt_at = clock_timestamp() WHERE outbox_id = ?", parent);
        openDigest(parent, night, 100);
        worker.poll();
        // then
        verify(sender, times(3)).send(any(), any(), eq("밤사이 새 소식 2개가 도착했어요."), any());
        assertThat(count()).isEqualTo(1);
        assertThat(attempts(parent)).isEqualTo(3);
        assertThat(history.findPinNextAllowedAt(recipient, firstPin)).isEmpty();
        assertThat(history.findPinNextAllowedAt(recipient, secondPin)).isEmpty();
    }

    @Test
    void 일반_묶음도_일일_한도에서_종료하고_재개하지_않는다() {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        attachFollowNotice(outbox, actor);
        routeNight(outbox);
        Long parent = digestId();
        openDigest(parent, night, 0);
        seed(10, policy.quotaDate(time.currentTime()));
        // when
        worker.poll();
        worker.poll();
        // then
        verifyNoInteractions(sender);
        assertThat(count()).isEqualTo(10);
        assertThat(blockReason(parent)).isEqualTo("DAILY_LIMIT");
        assertThat(attempts(parent)).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM notification_push_outbox WHERE id = ?", String.class, outbox))
                .isEqualTo("CANCELLED");
    }

    @Test
    void 묶음을_확정하고_워커가_중단되어도_같은_부모와_Delivery로_발송한다() throws Exception {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        attachFollowNotice(outbox, actor);
        routeNight(outbox);
        Long parent = digestId();
        openDigest(parent, night, 0);
        UUID oldLease = UUID.randomUUID();
        Long originalDelivery = initialize(parent, oldLease);
        jdbc.update("UPDATE notification_push_outbox SET lease_until = clock_timestamp() - interval '1 second' WHERE id = ?", parent);
        // when
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(worker::poll);
            var second = executor.submit(worker()::poll);
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        }
        // then
        verify(sender).send(any(), any(), any(), argThat(data -> parent.toString().equals(data.get("pushId"))));
        assertThat(jdbc.queryForList("SELECT id FROM notification_push_delivery WHERE outbox_id = ?", Long.class, parent))
                .containsExactly(originalDelivery);
        assertThat(count()).isEqualTo(1);
    }

    @Test
    void 묶음_대기중_OFF에서_ON으로_복구하면_발송시점_설정을_따른다() {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        attachFollowNotice(outbox, actor);
        routeNight(outbox);
        Long parent = digestId();
        settings.updateSettings(recipient, new NotificationSettingsRequest(null, false, false));
        settings.updateSettings(recipient, new NotificationSettingsRequest(null, true, false));
        // when
        openDigest(parent, night, 0);
        worker.poll();
        // then
        verify(sender).send(any(), any(), any(), argThat(data -> "FOLLOW".equals(data.get("type"))));
        assertThat(count()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"LIKE_CANCELLED", "PIN_HIDDEN"})
    void 좋아요_취소나_PIN_숨김이_발송_전_발생하면_묶음에서_제외한다(String reason) {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        Long pin = pin(recipient);
        makeLike(outbox, pin);
        attachLikeNotice(outbox, pin, actor);
        routeNight(outbox);
        Long parent = digestId();
        if (reason.equals("LIKE_CANCELLED")) {
            jdbc.update("DELETE FROM pin_like WHERE pin_id = ? AND member_id = ?", pin, actor);
        } else {
            jdbc.update("UPDATE pin SET report_count = 10 WHERE id = ?", pin);
        }
        // when
        openDigest(parent, night, 0);
        worker.poll();
        // then
        verifyNoInteractions(sender);
        assertThat(count()).isZero();
    }

    @Test
    void 오래된_묶음_정리는_원본과_Delivery를_삭제하고_인앱과_집계이력을_보존한다() {
        // given
        Instant night = tonight();
        doReturn(night).when(time).currentTime();
        attachFollowNotice(outbox, actor);
        routeNight(outbox);
        Long parent = digestId();
        openDigest(parent, night, 0);
        worker.poll();
        jdbc.update("""
                UPDATE notification_push_outbox SET expires_at = clock_timestamp() - interval '31 days',
                    available_at = clock_timestamp() - interval '32 days' WHERE id = ?
                """, parent);
        // when
        admissions.deleteExpiredHistoryBatch();
        // then
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE id IN (?, ?)",
                Long.class, parent, outbox)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_delivery WHERE outbox_id = ?",
                Long.class, parent)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification WHERE recipient_id = ?", Long.class, recipient))
                .isEqualTo(1);
        assertThat(count()).isEqualTo(1);
    }

    private Instant tonight() {
        return policy.quotaDate(time.currentTime()).atTime(21, 0).atZone(ZoneId.of("Asia/Seoul")).toInstant();
    }

    private void openDigest(Long id, Instant night, long seconds) {
        Instant release = com.example.plimap.domain.notification.service.NotificationPushNightPolicy.releaseAt(night).orElseThrow();
        jdbc.update("UPDATE notification_push_outbox SET available_at = clock_timestamp() - interval '1 second' WHERE id = ?", id);
        doReturn(release.plusSeconds(seconds)).when(time).currentTime();
    }

    private Long digestId() {
        return jdbc.queryForObject("SELECT id FROM notification_push_outbox WHERE recipient_id = ? AND type = 'NIGHT_DIGEST'",
                Long.class, recipient);
    }

    private UUID lease(Long id) {
        UUID lease = UUID.randomUUID();
        jdbc.update("UPDATE notification_push_outbox SET lease_id = ?, lease_until = clock_timestamp() + interval '120 seconds' WHERE id = ?",
                lease, id);
        return lease;
    }

    private void routeNight(Long id) {
        assertThat(admissions.route(id, lease(id))).isFalse();
    }

    private Long attachLikeNotice(Long id, Long pin, Long liker) {
        Long notice = jdbc.queryForObject("""
                INSERT INTO notification (recipient_id, actor_id, pin_id, type)
                VALUES (?, ?, ?, 'PIN_LIKED') RETURNING id
                """, Long.class, recipient, liker, pin);
        jdbc.update("UPDATE notification_push_outbox SET notification_id = ? WHERE id = ?", notice, id);
        return notice;
    }

    private void attachFollowNotice(Long id, Long follower) {
        jdbc.update("""
                UPDATE notification_push_outbox SET notification_id = (
                    SELECT max(id) FROM notification WHERE recipient_id = ? AND actor_id = ? AND type = 'FOLLOW')
                WHERE id = ?
                """, recipient, follower, id);
    }

    private Long newFollow() {
        Long follower = member();
        memberCommands.follow(follower, recipient);
        Long id = candidate(recipient, follower, null);
        attachFollowNotice(id, follower);
        return id;
    }

    private NotificationPushWorker worker() {
        return new NotificationPushWorker(deliveries, sender, sessions, transactions, admissions);
    }

    private Long member() {
        return members.save(Member.builder().name("테스트").nickname(UUID.randomUUID().toString().substring(0, 8)).build()).getId();
    }

    private Long candidate(Long receiver, Long source, Long pin) {
        return jdbc.queryForObject("""
                INSERT INTO notification_push_outbox (recipient_id, actor_id, pin_id, type, event_id, deduplication_key,
                    available_at, expires_at, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, clock_timestamp(), clock_timestamp() + interval '1 day',
                    'PENDING', clock_timestamp(), clock_timestamp()) RETURNING id
                """, Long.class, receiver, source, pin, pin == null ? "FOLLOW" : "PIN_LIKED", UUID.randomUUID(), UUID.randomUUID().toString());
    }

    private Long pin(Long owner) {
        return transactions.execute(tx -> {
            var place = Place.createMapSelection("장소", "서울", null,
                    new GeometryFactory(new PrecisionModel(), 4326).createPoint(new Coordinate(127, 37)));
            em.persist(place);
            var track = Track.create("YOUTUBE", UUID.randomUUID().toString(), "곡", "가수", null, null, null, null);
            em.persist(track);
            var placeTrack = PlaceTrack.create(place, track);
            em.persist(placeTrack);
            var pin = Pin.builder().member(em.getReference(Member.class, owner)).place(place).placeTrack(placeTrack)
                    .clipStartMs(0).introduction("테스트").isFeedPublic(true).build();
            em.persist(pin);
            em.flush();
            jdbc.update("INSERT INTO pin_like (pin_id, member_id) VALUES (?, ?)", pin.getId(), actor);
            return pin.getId();
        });
    }

    private void makeLike(Long id, Long pin) {
        jdbc.update("UPDATE notification_push_outbox SET type = 'PIN_LIKED', pin_id = ? WHERE id = ?", pin, id);
    }

    private void seed(int count, LocalDate date) {
        jdbc.update("""
                INSERT INTO notification_push_admission (member_id, quota_date, outbox_id, admitted_at)
                SELECT ?, ?::date, nextval(pg_get_serial_sequence('notification_push_outbox', 'id')), clock_timestamp()
                FROM generate_series(1, ?)
                """, recipient, date.toString(), count);
    }

    private Long initialize(Long id, UUID lease) {
        return transactions.execute(tx -> {
            jdbc.update("UPDATE notification_push_outbox SET lease_id = ?, lease_until = clock_timestamp() + interval '120 seconds' WHERE id = ?", lease, id);
            deliveries.createDeliveries(id);
            return deliveries.dueDeliveries(id).getFirst();
        });
    }

    private long count() {
        return jdbc.queryForObject("SELECT count(*) FROM notification_push_admission WHERE member_id = ?", Long.class, recipient);
    }

    private int attempts(Long id) {
        return jdbc.queryForObject("SELECT coalesce(sum(attempts), 0) FROM notification_push_delivery WHERE outbox_id = ?", Integer.class, id);
    }

    private String blockReason(Long id) {
        return jdbc.queryForObject("SELECT admission_block_reason FROM notification_push_outbox WHERE id = ?", String.class, id);
    }

    private void makeDue() {
        jdbc.update("UPDATE notification_push_delivery SET next_attempt_at = clock_timestamp() - interval '1 second' WHERE outbox_id = ?", outbox);
        jdbc.update("UPDATE notification_push_outbox SET available_at = clock_timestamp() - interval '1 second' WHERE id = ?", outbox);
    }

    private int backendPid() {
        return jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
    }

    private void setLockTimeout() {
        jdbc.execute("SET LOCAL lock_timeout = '15s'");
    }

    private void awaitMemberLock(int waiter, int blocker) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        do {
            jdbc.execute("SELECT pg_stat_clear_snapshot()");
            boolean waiting = Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1 FROM pg_stat_activity
                        WHERE pid = ? AND wait_event_type = 'Lock'
                          AND ? = ANY(pg_blocking_pids(pid))
                          AND query ~* 'from[[:space:]]+member([[:space:]]|$)'
                          AND query ILIKE '%FOR NO KEY UPDATE%'
                    )
                    """, Boolean.class, waiter, blocker));
            if (waiting) {
                return;
            }
            try {
                Thread.sleep(25);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AssertionError(exception);
            }
        } while (System.nanoTime() < deadline);
        throw new AssertionError("PostgreSQL 회원 락 대기를 확인하지 못했습니다. waiter=" + waiter + ", blocker=" + blocker);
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
