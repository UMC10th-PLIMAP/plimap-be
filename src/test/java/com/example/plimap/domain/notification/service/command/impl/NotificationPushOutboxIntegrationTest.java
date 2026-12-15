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
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.member.event.MemberFollowedEvent;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.member.service.command.MemberWithdrawalCommandService;
import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushOutboxService;
import com.example.plimap.domain.notification.sse.NotificationEmitterRegistry;
import com.example.plimap.domain.notification.service.query.NotificationQueryService;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.event.PinLikedEvent;
import com.example.plimap.domain.pin.service.command.PinCommandService;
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
    @Autowired private MemberCommandService memberCommands;
    @Autowired private MemberWithdrawalCommandService withdrawals;
    @Autowired private PinCommandService pinCommands;
    @Autowired private NotificationQueryService queries;
    @Autowired private NotificationPushOutboxService outbox;
    @MockitoBean private FirebaseApp firebaseApp;
    @MockitoBean private FirebaseMessaging firebaseMessaging;
    @MockitoBean private com.example.plimap.global.external.fcm.FcmHttpClient fcmHttpClient;
    @MockitoBean private NotificationEmitterRegistry sse;

    @Test
    void 좋아요와_팔로우_커밋은_인앱_알림과_후보를_함께_저장한다() {
        Long recipient = createMember();
        Long actor = createMember();
        Long pinId = createPin(recipient);
        PinLikedEvent like = new PinLikedEvent(pinId, recipient, actor);
        MemberFollowedEvent follow = new MemberFollowedEvent(actor, recipient);

        transactions.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO pin_like (pin_id, member_id, notification_event_id) VALUES (?, ?, ?)",
                    pinId, actor, like.eventId());
            insertFollow(recipient, actor, follow.eventId());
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
        insertFollow(recipient, actor, eventId);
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
        Long actor = createMember();
        insertFollow(recipient, actor, eventId);
        notifications.createFollowNotification(recipient, actor, eventId);

        jdbc.update("DELETE FROM notification WHERE recipient_id = ?", recipient);
        assertThat(candidateCount(eventId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT notification_id FROM notification_push_outbox WHERE event_id = ?", Long.class, eventId))
                .isNull();

        jdbc.update("DELETE FROM member WHERE id = ?", recipient);
        assertThat(candidateCount(eventId)).isZero();
    }

    @Test
    void 여러_행위자의_좋아요를_한_묶음에_저장하고_최근_닉네임을_조회한다() throws Exception {
        Long recipient = createMember();
        Long one = createMember();
        Long two = createMember();
        Long pinId = createPin(recipient);

        race(() -> like(pinId, one), () -> like(pinId, two));
        Long recent = jdbc.queryForObject("""
                SELECT c.actor_id FROM notification_like_contribution c JOIN notification n ON n.id = c.notification_id
                WHERE n.recipient_id = ? ORDER BY c.occurred_at DESC, c.actor_id DESC LIMIT 1
                """, Long.class, recipient);
        jdbc.update("UPDATE member SET nickname = ? WHERE id = ?", "새닉네임", recent);

        var items = queries.findNotifications(recipient, null, 10).data();
        assertThat(items).singleElement().satisfies(item -> {
            assertThat(item.actorCount()).isEqualTo(2);
            assertThat(item.actorId()).isEqualTo(recent);
            assertThat(item.actorNickname()).isEqualTo("새닉네임");
        });
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT count(DISTINCT notification_id) FROM notification_push_outbox
                WHERE recipient_id = ?
                """, Integer.class, recipient)).isEqualTo(1);
    }

    @Test
    void 한국_자정_경계와_다른_핀은_별도_묶음을_사용한다() {
        Long recipient = createMember();
        Long first = createMember();
        Long second = createMember();
        Long pin = createPin(recipient);
        Long otherPin = createPin(recipient);

        projectLikeAt(pin, recipient, first, "2026-12-12T14:59:59.999999Z");
        projectLikeAt(pin, recipient, second, "2026-12-12T15:00:00Z");
        projectLikeAt(otherPin, recipient, first, "2026-12-12T15:00:00Z");

        assertThat(notificationCount(recipient)).isEqualTo(3);
        assertThat(jdbc.queryForList("""
                SELECT group_date::text FROM notification WHERE recipient_id = ? AND pin_id = ?
                ORDER BY group_date
                """, String.class, recipient, pin)).containsExactly("2026-12-12", "2026-12-13");
    }

    @Test
    void 좋아요_일부_취소는_해당_후보만_취소하고_남은_행위자를_표시한다() {
        Long recipient = createMember();
        Long first = createMember();
        Long second = createMember();
        Long pin = createPin(recipient);
        fixedLike(pin, first);
        fixedLike(pin, second);

        cancelLike(pin, second);
        cancelLike(pin, second);

        assertThat(queries.findNotifications(recipient, null, 10).data()).singleElement().satisfies(item -> {
            assertThat(item.actorId()).isEqualTo(first);
            assertThat(item.actorCount()).isEqualTo(1);
        });
        assertThat(outboxCount(recipient, "CANCELLED")).isEqualTo(1);
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);

        cancelLike(pin, first);
        assertThat(queries.findNotifications(recipient, null, 10).data()).isEmpty();
        fixedLike(pin, first);
        assertThat(notificationCount(recipient)).isEqualTo(1);
        assertThat(outboxCount(recipient, "CANCELLED")).isEqualTo(2);
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);
    }

    @Test
    void 읽은_좋아요는_표시를_유지하되_기여와_푸시_후보를_제거한다() {
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        fixedLike(pin, actor);
        jdbc.update("UPDATE notification SET read_at = clock_timestamp() WHERE recipient_id = ?", recipient);

        cancelLike(pin, actor);

        assertThat(queries.findNotifications(recipient, null, 10).data()).singleElement().satisfies(item -> {
            assertThat(item.read()).isTrue();
            assertThat(item.actorId()).isEqualTo(actor);
        });
        assertThat(jdbc.queryForObject("SELECT actor_count FROM notification WHERE recipient_id = ?",
                Integer.class, recipient)).isZero();
        assertThat(outboxCount(recipient, "CANCELLED")).isEqualTo(1);
    }

    @Test
    void 언팔로우_롤백은_알림과_후보를_되돌리고_24시간_내_재팔로우는_기존_알림을_복구한다() {
        Long recipient = createMember();
        Long actor = createMember();
        memberCommands.follow(actor, recipient);
        Long original = queries.findNotifications(recipient, null, 10).data().getFirst().notificationId();

        transactions.executeWithoutResult(status -> {
            memberCommands.unfollow(actor, recipient);
            assertThat(outboxCount(recipient, "CANCELLED")).isEqualTo(1);
            status.setRollbackOnly();
        });
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);

        memberCommands.unfollow(actor, recipient);
        assertThat(queries.findNotifications(recipient, null, 10).data()).isEmpty();
        memberCommands.follow(actor, recipient);
        assertThat(queries.findNotifications(recipient, null, 10).data())
                .extracting(item -> item.notificationId()).containsExactly(original);
        assertThat(outboxCount(recipient, "PENDING")).isZero();

        memberCommands.unfollow(actor, recipient);
        jdbc.update("UPDATE notification_follow_history SET unfollowed_at = clock_timestamp() - interval '25 hours' "
                + "WHERE recipient_id = ? AND actor_id = ?", recipient, actor);
        memberCommands.follow(actor, recipient);
        assertThat(queries.findNotifications(recipient, null, 10).data()).singleElement()
                .satisfies(item -> assertThat(item.notificationId()).isNotEqualTo(original));
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);
    }

    @Test
    void 차단은_양방향_알림과_해당_기여를_숨기고_해제로_자동_복구하지_않는다() {
        Long recipient = createMember();
        Long blocked = createMember();
        Long remaining = createMember();
        Long pin = createPin(recipient);
        memberCommands.follow(blocked, recipient);
        memberCommands.follow(recipient, blocked);
        fixedLike(pin, remaining);
        fixedLike(pin, blocked);

        memberCommands.block(recipient, blocked);
        memberCommands.unblock(recipient, blocked);

        assertThat(queries.findNotifications(recipient, null, 10).data()).singleElement().satisfies(item -> {
            assertThat(item.actorId()).isEqualTo(remaining);
            assertThat(item.actorCount()).isEqualTo(1);
        });
        assertThat(queries.findNotifications(blocked, null, 10).data()).isEmpty();
        assertThat(outboxCount(recipient, "CANCELLED")).isEqualTo(2);
        assertThat(outboxCount(blocked, "CANCELLED")).isEqualTo(1);
        memberCommands.follow(blocked, recipient);
        fixedLike(pin, blocked);
        assertThat(queries.findNotifications(recipient, null, 10).data()).hasSize(2);
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(3);
    }

    @Test
    void 신고_10회_도달에서만_핀의_알림과_대기_후보를_정리한다() {
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        fixedLike(pin, actor);
        for (int count = 0; count < 9; count++) {
            pinCommands.increaseReportCount(pin);
        }
        assertThat(notificationCount(recipient)).isEqualTo(1);
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);

        pinCommands.increaseReportCount(pin);
        pinCommands.increaseReportCount(pin);

        assertThat(notificationCount(recipient)).isZero();
        assertThat(outboxCount(recipient, "CANCELLED")).isEqualTo(1);
    }

    @Test
    void 정지_수신자의_인앱은_허용하되_일반_후보와_정지_행위자의_알림은_제한한다() {
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        fixedLike(pin, actor);
        memberCommands.applySanction(recipient, SuspensionPeriod.ONE_DAY, ReportCategory.OTHER, "테스트");
        Long otherActor = createMember();
        fixedLike(pin, otherActor);
        memberCommands.follow(otherActor, recipient);

        assertThat(notificationCount(recipient)).isEqualTo(2);
        assertThat(outboxCount(recipient, "CANCELLED")).isEqualTo(1);
        assertThat(outboxCount(recipient, "PENDING")).isZero();

        Long otherPin = createPin(actor);
        fixedLike(otherPin, recipient);
        assertThat(notificationCount(actor)).isZero();
        assertThat(outboxCount(actor, "PENDING")).isZero();
    }

    @Test
    void 최근_행위자가_자동_탈퇴해도_다른_행위자가_있는_묶음은_유지된다() {
        Long recipient = createMember();
        Long first = createMember();
        Long leaving = createMember();
        Long pin = createPin(recipient);
        fixedLike(pin, first);
        fixedLike(pin, leaving);

        withdrawals.withdrawByPenalty(leaving);

        assertThat(queries.findNotifications(recipient, null, 10).data()).singleElement().satisfies(item -> {
            assertThat(item.actorId()).isEqualTo(first);
            assertThat(item.actorCount()).isEqualTo(1);
        });
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);
    }

    @Test
    void 취소_후_재등록된_관계에_이전_이벤트를_재생해도_알림이나_후보가_늘지_않는다() {
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        UUID previous = projectLikeAt(pin, recipient, actor, "2026-12-12T14:00:00Z");
        jdbc.update("UPDATE pin SET like_count = 1 WHERE id = ?", pin);
        cancelLike(pin, actor);
        fixedLike(pin, actor);

        notifications.createPinLikedNotification(recipient, actor, pin, previous);

        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);
        assertThat(outboxCount(recipient, "CANCELLED")).isEqualTo(1);
    }

    @Test
    void 좋아요_등록_트랜잭션과_취소가_경합해도_최종_미등록_상태에는_활성_알림이_없다() throws Exception {
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);

        raceAfterMutation(() -> like(pin, actor), () -> cancelLike(pin, actor));

        assertThat(queries.findNotifications(recipient, null, 10).data()).isEmpty();
        assertThat(outboxCount(recipient, "PENDING")).isZero();
    }

    @Test
    void 팔로우_트랜잭션과_언팔로우가_경합해도_최종_미등록_상태에는_활성_알림이_없다() throws Exception {
        Long recipient = createMember();
        Long actor = createMember();

        raceAfterMutation(() -> memberCommands.follow(actor, recipient), () -> memberCommands.unfollow(actor, recipient));

        assertThat(queries.findNotifications(recipient, null, 10).data()).isEmpty();
        assertThat(outboxCount(recipient, "PENDING")).isZero();
    }

    @Test
    void 차단과_경합한_좋아요는_차단_해제_뒤에_다시_나타나지_않는다() throws Exception {
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);

        raceAfterMutation(() -> like(pin, actor), () -> memberCommands.block(recipient, actor));
        memberCommands.unblock(recipient, actor);

        assertThat(queries.findNotifications(recipient, null, 10).data()).isEmpty();
        assertThat(outboxCount(recipient, "PENDING")).isZero();
    }

    @Test
    void 숨김과_경합한_좋아요는_대기_후보를_남기지_않는다() throws Exception {
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        jdbc.update("UPDATE pin SET report_count = 9 WHERE id = ?", pin);

        raceAfterMutation(() -> like(pin, actor), () -> pinCommands.increaseReportCount(pin));

        assertThat(notificationCount(recipient)).isZero();
        assertThat(outboxCount(recipient, "PENDING")).isZero();
    }

    @Test
    void 탈퇴와_경합한_좋아요는_대기_후보를_남기지_않는다() throws Exception {
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);

        raceAfterMutation(() -> like(pin, actor), () -> withdrawals.withdrawByPenalty(actor));

        assertThat(notificationCount(recipient)).isZero();
        assertThat(outboxCount(recipient, "PENDING")).isZero();
    }

    @Test
    void 이전_인앱이_삭제되어도_24시간_내_재팔로우의_푸시는_억제한다() {
        Long recipient = createMember();
        Long actor = createMember();
        memberCommands.follow(actor, recipient);
        memberCommands.unfollow(actor, recipient);
        jdbc.update("DELETE FROM notification WHERE recipient_id = ?", recipient);

        memberCommands.follow(actor, recipient);

        assertThat(notificationCount(recipient)).isEqualTo(1);
        assertThat(outboxCount(recipient, "PENDING")).isZero();
    }

    @Test
    void 핀_삭제와_소유자_탈퇴가_경합해도_완료된다() throws Exception {
        Long owner = createMember();
        Long pin = createPin(owner);
        like(pin, createMember());
        Member member = members.findById(owner).orElseThrow();

        raceAfterMutation(() -> pinCommands.deletePin(member, pin), () -> withdrawals.withdrawByPenalty(owner));

        assertThat(notificationCount(owner)).isZero();
        assertThat(outboxCount(owner, "PENDING")).isZero();
    }

    @Test
    void 핀_삭제와_제재가_경합하면_삭제된_핀의_제재는_롤백된다() throws Exception {
        Long owner = createMember();
        Long pin = createPin(owner);
        like(pin, createMember());
        Member member = members.findById(owner).orElseThrow();

        raceAfterMutation(() -> pinCommands.deletePin(member, pin), () -> {
            TransactionTemplate sanction = new TransactionTemplate(transactions.getTransactionManager());
            sanction.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            assertThatThrownBy(() -> sanction.executeWithoutResult(status -> {
                memberCommands.applySanction(owner, SuspensionPeriod.ONE_DAY, ReportCategory.OTHER, "테스트");
                pinCommands.penalizePin(pin);
            })).isInstanceOf(com.example.plimap.domain.pin.exception.PinException.class);
        });

        assertThat(notificationCount(owner)).isZero();
        assertThat(outboxCount(owner, "PENDING")).isZero();
    }

    @Test
    void 지연된_재팔로우_사이에_언팔로우해도_회수_대상을_유지한다() {
        Long recipient = createMember();
        Long actor = createMember();
        memberCommands.follow(actor, recipient);
        Long original = queries.findNotifications(recipient, null, 10).data().getFirst().notificationId();
        memberCommands.unfollow(actor, recipient);
        // 재팔로우 AFTER_COMMIT 처리가 실행되기 전에 다시 언팔로우한 상황이다.
        transactions.executeWithoutResult(status ->
                events.publishEvent(new com.example.plimap.domain.member.event.MemberUnfollowedEvent(actor, recipient)));
        memberCommands.follow(actor, recipient);
        assertThat(queries.findNotifications(recipient, null, 10).data())
                .extracting(item -> item.notificationId()).containsExactly(original);
        assertThat(outboxCount(recipient, "PENDING")).isZero();
    }

    @Test
    void 핀_생성_알림과_팔로워_탈퇴가_경합해도_완료된다() throws Exception {
        Long author = createMember();
        Long follower = createMember();
        memberCommands.follow(follower, author);
        Long pin = createPin(author);
        race(() -> notifications.createPinCreatedNotifications(pin, author),
                () -> withdrawals.withdrawByPenalty(follower));
        assertThat(notificationCount(follower)).isZero();
    }

    private void raceAfterMutation(Runnable mutation, Runnable contender) throws Exception {
        CountDownLatch changed = new CountDownLatch(1);
        CountDownLatch competing = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> transactions.executeWithoutResult(status -> {
                mutation.run();
                changed.countDown();
                await(competing);
            }));
            var second = executor.submit(() -> transactions.executeWithoutResult(status -> {
                await(changed);
                competing.countDown();
                contender.run();
            }));
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        }
    }

    private UUID projectLikeAt(Long pin, Long recipient, Long actor, String occurredAt) {
        UUID eventId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO pin_like (pin_id, member_id, notification_event_id, created_at)
                VALUES (?, ?, ?, CAST(? AS TIMESTAMPTZ))
                """, pin, actor, eventId, occurredAt);
        notifications.createPinLikedNotification(recipient, actor, pin, eventId);
        return eventId;
    }

    private void fixedLike(Long pin, Long actor) {
        Long owner = jdbc.queryForObject("SELECT member_id FROM pin WHERE id = ?", Long.class, pin);
        projectLikeAt(pin, owner, actor, "2026-12-12T14:00:00Z");
        jdbc.update("UPDATE pin SET like_count = like_count + 1 WHERE id = ?", pin);
    }
    private void like(Long pin, Long actor) {
        pinCommands.createPinLike(members.findById(actor).orElseThrow(), pin);
    }

    private void cancelLike(Long pin, Long actor) {
        pinCommands.deletePinLike(members.findById(actor).orElseThrow(), pin);
    }

    private int outboxCount(Long recipient, String status) {
        return jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE recipient_id = ? AND status = ?",
                Integer.class, recipient, status);
    }

    private void race(Runnable first, Runnable second) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { await(start); first.run(); });
            var b = executor.submit(() -> { await(start); second.run(); });
            start.countDown();
            a.get(15, TimeUnit.SECONDS);
            b.get(15, TimeUnit.SECONDS);
        }
    }

    private void insertFollow(Long recipient, Long actor, UUID eventId) {
        jdbc.update("""
                INSERT INTO member_follow (follower_id, following_id, notification_event_id, notification_event_at)
                VALUES (?, ?, ?, clock_timestamp())
                """, actor, recipient, eventId);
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
