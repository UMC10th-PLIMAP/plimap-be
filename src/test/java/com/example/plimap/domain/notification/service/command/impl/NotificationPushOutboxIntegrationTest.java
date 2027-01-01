package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.dto.request.MemberReqDTO;
import com.example.plimap.domain.admin.service.command.AdminCommandService;
import com.example.plimap.domain.report.entity.Report;
import com.example.plimap.domain.notification.service.command.ServiceNotificationCommandService;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.member.event.MemberFollowedEvent;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.member.service.command.MemberWithdrawalCommandService;
import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.enums.NotificationCategory;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushOutboxService;
import com.example.plimap.domain.notification.sse.NotificationEmitterRegistry;
import com.example.plimap.domain.notification.service.query.NotificationQueryService;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.event.PinLikedEvent;
import com.example.plimap.domain.pin.service.command.PinCommandService;
import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.place.service.command.PlaceBookmarkCommandService;
import com.example.plimap.domain.place.service.command.PlaceFirstPinCommandService;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository;
import com.example.plimap.domain.notification.repository.TodaySongReactionNoticeRepository.Target;
import com.example.plimap.domain.notification.service.command.FcmSendService;
import com.example.plimap.domain.notification.service.command.FcmSessionCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushAdmissionCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushWorker;
import com.example.plimap.domain.notification.service.command.TodaySongReactionNotificationService;
import com.example.plimap.domain.todaysong.dto.request.TodaySongRequest;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.entity.MoodEmoji;
import com.example.plimap.domain.todaysong.service.command.TodaySongCommandService;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest;
import com.example.plimap.domain.notification.dto.response.NotificationResponse;
import com.example.plimap.domain.notification.enums.NotificationType;
import com.example.plimap.domain.notification.service.command.NotificationSettingsCommandService;
import com.example.plimap.domain.notification.service.query.NotificationSettingsQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import com.example.plimap.domain.notification.repository.NotificationSettingsRepository;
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

@SpringBootTest(properties = {"plimap.fcm.enabled=true", "plimap.fcm.outbox-enabled=true",
        "plimap.notification.pin-save-enabled=true", "plimap.notification.service-enabled=true"})
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
class NotificationPushOutboxIntegrationTest {
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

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
    @Autowired private NotificationSettingsCommandService settings;
    @Autowired private NotificationSettingsQueryService settingsQuery;
    @Autowired private NotificationSettingsRepository settingsRepository;
    @Autowired private PlaceBookmarkCommandService bookmarks;
    @Autowired private PlaceFirstPinCommandService firstPins;
    @Autowired private NotificationPushDeliveryRepository deliveries;
    @Autowired private NotificationPushAdmissionCommandService admissions;
    @Autowired private TodaySongCommandService todaySongs;
    @Autowired private TodaySongReactionNotificationService reactionNotices;
    @Autowired private FcmSessionCommandService sessions;
    @Autowired private ServiceNotificationCommandService serviceNotifications;
    @Autowired private AdminCommandService adminCommands;
    @Autowired private com.example.plimap.domain.member.service.command.MemberInteractionLock memberInteractionLock;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.example.plimap.domain.notification.repository.NotificationTimeRepository timeRepository;
    @MockitoBean private Clock clock;
    @MockitoBean private FirebaseApp firebaseApp;
    @MockitoBean private FirebaseMessaging firebaseMessaging;
    @MockitoBean private com.example.plimap.global.external.fcm.FcmHttpClient fcmHttpClient;
    @MockitoBean private NotificationEmitterRegistry sse;

    @BeforeEach
    void currentClock() {
        org.mockito.Mockito.when(clock.instant()).thenAnswer(call -> Instant.now());
    }

    @Autowired
    private com.example.plimap.domain.notification.service.command.NotificationReadCommandService readService;

    @Test
    void 오늘의_곡은_첫_반응과_고정_창의_가장_높은_단계를_한_번씩_등록한다() {
        // given
        Long owner = createMember();
        Long song = createTodaySong(owner);
        Instant now = nextDayAt(12);
        org.mockito.Mockito.doReturn(now).when(timeRepository).currentTime();
        Long first = createMember();
        todaySongs.react(first, song, new TodaySongRequest.Reaction("heart"));
        todaySongs.react(first, song, new TodaySongRequest.Reaction("fire"));
        todaySongs.react(createMember(), song, new TodaySongRequest.Reaction("heart"));
        java.sql.Timestamp firstDispatch = jdbc.queryForObject(
                "SELECT dispatch_at FROM today_song_reaction_notice WHERE today_song_id = ?", java.sql.Timestamp.class, song);

        // when
        org.mockito.Mockito.doReturn(now.plusSeconds(30)).when(timeRepository).currentTime();
        for (int count = 2; count < 10; count++) {
            todaySongs.react(createMember(), song, new TodaySongRequest.Reaction("heart"));
        }

        // then
        assertThat(jdbc.queryForObject("SELECT dispatch_at FROM today_song_reaction_notice WHERE today_song_id = ?",
                java.sql.Timestamp.class, song)).isEqualTo(firstDispatch);
        assertThat(todaySongPushTiers(owner)).containsExactly(1);

        org.mockito.Mockito.doReturn(now.plusSeconds(120)).when(timeRepository).currentTime();
        reactionNotices.dispatch(new Target(song, owner));
        reactionNotices.dispatch(new Target(song, owner));
        assertThat(todaySongPushTiers(owner)).containsExactly(1, 10);

        todaySongs.deleteTodaySong(owner, song);
        assertThat(queries.findNotifications(owner, null, 20, NotificationCategory.MAJOR).data()).isEmpty();
        assertThat(jdbc.queryForList("SELECT status FROM notification_push_outbox WHERE recipient_id = ? AND type = 'TODAY_SONG_REACTION'",
                String.class, owner)).containsOnly("CANCELLED");
    }

    @Test
    void 오늘의_곡_푸시를_꺼도_인앱_반응_알림은_생긴다() {
        // given
        Long owner = createMember();
        Long song = createTodaySong(owner);
        settings.updateSettings(owner, new NotificationSettingsRequest(null, null, false, false));

        // when
        todaySongs.react(createMember(), song, new TodaySongRequest.Reaction("heart"));

        // then
        assertThat(todaySongPushTiers(owner)).isEmpty();
        assertThat(queries.findNotifications(owner, null, 20, NotificationCategory.MAJOR).data())
                .singleElement().satisfies(item -> assertThat(item.todaySongId()).isEqualTo(song));
    }

    @Test
    void 같은_곡의_야간_반응_후보는_하나로_묶고_곡_랜딩을_유지한다() {
        // given
        Long owner = createMember();
        Long song = createTodaySong(owner);
        Instant now = nextDayAt(22);
        org.mockito.Mockito.doReturn(now).when(timeRepository).currentTime();
        for (int count = 0; count < 5; count++) {
            todaySongs.react(createMember(), song, new TodaySongRequest.Reaction("heart"));
        }
        org.mockito.Mockito.doReturn(now.plusSeconds(120)).when(timeRepository).currentTime();
        reactionNotices.dispatch(new Target(song, owner));

        // when
        Long parent = jdbc.queryForObject("""
                SELECT id FROM notification_push_outbox WHERE recipient_id = ? AND type = 'NIGHT_DIGEST'
                """, Long.class, owner);
        Instant release = now.plus(Duration.ofHours(10));
        var content = deliveries.digestContent(parent, owner, release, release.minus(Duration.ofDays(30)));

        // then
        assertThat(todaySongPushTiers(owner)).containsExactly(1, 5);
        assertThat(content).hasValueSatisfying(push -> {
            assertThat(push.type()).isEqualTo("TODAY_SONG_REACTION");
            assertThat(push.todaySongId()).isEqualTo(song);
            assertThat(push.reactionTier()).isEqualTo(5);
            assertThat(push.count()).isEqualTo(5L);
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void 최근_반응자와_다른_반응자의_탈퇴를_곡별_알림에_반영한다(boolean latestWithdraws) {
        // given
        Long owner = createMember();
        Long song = createTodaySong(owner);
        Long first = createMember();
        Long latest = createMember();
        Instant reactionAt = Instant.now();

        when(clock.instant()).thenReturn(reactionAt);
        todaySongs.react(first, song, new TodaySongRequest.Reaction("heart"));
        when(clock.instant()).thenReturn(reactionAt.plusSeconds(1));
        todaySongs.react(latest, song, new TodaySongRequest.Reaction("fire"));
        var original = queries.findNotifications(owner, null, 20, NotificationCategory.MAJOR).data().getFirst();
        assertThat(original.actorId()).isEqualTo(latest);
        readService.markRead(owner, original.notificationId());

        // when
        withdrawals.withdrawByPenalty(latestWithdraws ? latest : first);

        // then
        assertThat(queries.findNotifications(owner, null, 20, NotificationCategory.MAJOR).data())
                .singleElement().satisfies(item -> {
                    assertThat(item.notificationId()).isEqualTo(original.notificationId());
                    assertThat(item.actorId()).isEqualTo(latestWithdraws ? first : latest);
                    assertThat(item.actorCount()).isOne();
                    assertThat(item.reactionEmojiId()).isEqualTo(latestWithdraws ? "heart" : "fire");
                    assertThat(item.createdAt()).isEqualTo(original.createdAt());
                    assertThat(item.read()).isTrue();
                });

        withdrawals.withdrawByPenalty(latestWithdraws ? first : latest);
        assertThat(queries.findNotifications(owner, null, 20, NotificationCategory.MAJOR).data()).isEmpty();
    }

    @Test
    void 두_반응자의_동시_탈퇴를_모두_집계에서_제외한다() throws Exception {
        // given
        Long owner = createMember();
        Long song = createTodaySong(owner);
        Long remaining = createMember();
        Long firstLeaving = createMember();
        Long secondLeaving = createMember();
        var reaction = new TodaySongRequest.Reaction("heart");
        todaySongs.react(remaining, song, reaction);
        todaySongs.react(firstLeaving, song, reaction);
        todaySongs.react(secondLeaving, song, reaction);

        // when
        race(() -> withdrawals.withdrawByPenalty(firstLeaving), () -> withdrawals.withdrawByPenalty(secondLeaving));

        // then
        assertThat(queries.findNotifications(owner, null, 20, NotificationCategory.MAJOR).data())
                .singleElement().satisfies(item -> {
                    assertThat(item.actorId()).isEqualTo(remaining);
                    assertThat(item.actorCount()).isOne();
                });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void 정지된_반응자를_발송_직전에_제외하고_단계와_문구를_같은_인원으로_판정한다(boolean night) {
        // given
        Long owner = createMember();
        Long song = createTodaySong(owner);
        Instant now = nextDayAt(night ? 22 : 12);
        org.mockito.Mockito.doReturn(now).when(timeRepository).currentTime();
        Instant reactionAt = Instant.now();
        List<Long> reactors = new ArrayList<>();
        for (int index = 0; index < 6; index++) {
            Long reactor = createMember();
            reactors.add(reactor);
            jdbc.update("UPDATE member SET nickname = ? WHERE id = ?", "반응" + reactor, reactor);
            when(clock.instant()).thenReturn(reactionAt.plusSeconds(index));
            todaySongs.react(reactor, song, new TodaySongRequest.Reaction("heart"));
        }
        Instant dispatchAt = now.plusSeconds(120);
        org.mockito.Mockito.doReturn(dispatchAt).when(timeRepository).currentTime();
        reactionNotices.dispatch(new Target(song, owner));

        Long stage = jdbc.queryForObject("""
                SELECT id FROM notification_push_outbox WHERE recipient_id = ? AND reaction_tier = 5
                """, Long.class, owner);
        Long parent = jdbc.queryForObject(
                "SELECT digest_parent_id FROM notification_push_outbox WHERE id = ?", Long.class, stage);
        Instant release = night ? now.plus(Duration.ofHours(10)) : dispatchAt;
        Long delivery = null;
        if (!night) {
            UUID session = sessions.create(owner, Duration.ofDays(1));
            sessions.register(owner, session, "mock-reaction-" + UUID.randomUUID());
            transactions.executeWithoutResult(status -> deliveries.createDeliveries(stage));
            delivery = deliveries.dueDeliveries(stage).getFirst();
        }

        // when
        memberCommands.applySanction(reactors.getLast(), SuspensionPeriod.ONE_DAY, ReportCategory.OTHER, "테스트");

        // then
        var content = night
                ? deliveries.digestContent(parent, owner, release, release.minus(Duration.ofDays(30)))
                : deliveries.findAttempt(stage, delivery).map(attempt -> attempt.getContent());
        assertThat(content).hasValueSatisfying(push -> {
            assertThat(push.actorId()).isEqualTo(reactors.get(4));
            assertThat(push.nickname()).isEqualTo("반응" + reactors.get(4));
            assertThat(push.count()).isEqualTo(5L);
        });
        if (!night) {
            assertThat(deliveries.isEligible(stage, release)).isTrue();
        }

        memberCommands.applySanction(reactors.get(1), SuspensionPeriod.ONE_DAY, ReportCategory.OTHER, "테스트");
        if (night) {
            assertThat(deliveries.digestContent(parent, owner, release, release.minus(Duration.ofDays(30))))
                    .hasValueSatisfying(push -> {
                        assertThat(push.reactionTier()).isOne();
                        assertThat(push.actorId()).isEqualTo(reactors.getFirst());
                    });
        } else {
            assertThat(deliveries.isEligible(stage, release)).isFalse();
            assertThat(deliveries.findAttempt(stage, delivery)).isEmpty();
        }
    }

    private Instant nextDayAt(int hour) {
        return Instant.now().atZone(KST).toLocalDate().plusDays(1).atTime(hour, 0).atZone(KST).toInstant();
    }

    private List<Integer> todaySongPushTiers(Long owner) {
        return jdbc.queryForList("""
                SELECT reaction_tier FROM notification_push_outbox
                WHERE recipient_id = ? AND type = 'TODAY_SONG_REACTION' ORDER BY reaction_tier
                """, Integer.class, owner);
    }

    private Long createTodaySong(Long owner) {
        return transactions.execute(status -> {
            Track track = Track.create("YOUTUBE", UUID.randomUUID().toString(), "곡", "가수",
                    null, "https://example.com/cover.jpg", null, 45_000);
            entityManager.persist(track);
            TodaySong song = TodaySong.create(entityManager.getReference(Member.class, owner),
                    track, track.getId(), 0, entityManager.getReference(MoodEmoji.class, "SLEEPY"));
            entityManager.persist(song);
            return song.getId();
        });
    }

    @Test
    void 가입완료와_첫PIN_유도는_한번만_생성하며_목록_SSE_읽음을_재사용한다() throws Exception {
        Long member = createMember();
        Long existing = createMember();
        serviceNotifications.processBatch();
        assertThat(serviceTypes(member)).isEmpty();
        assertThat(serviceTypes(existing)).isEmpty();

        var request = onboardingRequest();
        memberCommands.completeOnboarding(member, request);
        assertThatThrownBy(() -> memberCommands.completeOnboarding(member, request))
                .isInstanceOf(com.example.plimap.domain.member.exception.MemberException.class);
        assertThat(serviceTypes(member)).containsExactly("WELCOME");
        assertThat(jdbc.queryForObject("""
                SELECT reminder_due_at BETWEEN clock_timestamp() + interval '23 hours 59 minutes'
                    AND clock_timestamp() + interval '24 hours 1 minute'
                FROM notification_onboarding WHERE member_id = ?
                """, Boolean.class, member)).isTrue();
        jdbc.update("UPDATE notification_onboarding SET reminder_due_at = clock_timestamp() + interval '1 minute' WHERE member_id = ?", member);
        serviceNotifications.processBatch();
        assertThat(serviceTypes(member)).containsExactly("WELCOME");

        jdbc.update("UPDATE notification_onboarding SET reminder_due_at = clock_timestamp() WHERE member_id = ?", member);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(serviceNotifications::processBatch);
            var second = executor.submit(serviceNotifications::processBatch);
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        }
        var items = queries.findNotifications(member, null, 10,
                com.example.plimap.domain.notification.enums.NotificationCategory.SERVICE).data();
        assertThat(items).hasSize(2).allSatisfy(item -> {
            assertThat(item.actorId()).isNull();
            assertThat(item.pinId()).isNull();
            verify(sse).sendToMember(eq(member), eq("notification"),
                    org.mockito.ArgumentMatchers.argThat(sent -> sent instanceof NotificationResponse.Item value
                            && value.notificationId().equals(item.notificationId())));
        });
        assertThat(queries.findNotifications(member, null, 10).data()).hasSize(2);
        assertThat(queries.countUnread(member)).isEqualTo(2);
        readService.markRead(member, items.getFirst().notificationId());
        assertThat(queries.countUnread(member)).isEqualTo(1);
        jdbc.update("DELETE FROM notification WHERE recipient_id = ?", member);
        serviceNotifications.processBatch();
        assertThat(serviceTypes(member)).isEmpty();
        assertNoServicePush(member);
    }

    @Test
    void 첫_PIN_등록_후_삭제되어도_첫_PIN_유도를_생성하지_않는다() {
        Long member = createMember();
        memberCommands.completeOnboarding(member, onboardingRequest());
        Long pin = createPin(member);
        transactions.executeWithoutResult(status -> events.publishEvent(
                new com.example.plimap.domain.pin.event.PinCreatedEvent(pin, member)));
        pinCommands.deletePin(members.findById(member).orElseThrow(), pin);
        jdbc.update("UPDATE notification_onboarding SET reminder_due_at = clock_timestamp() WHERE member_id = ?", member);
        serviceNotifications.processBatch();
        assertThat(serviceTypes(member)).containsExactly("WELCOME");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_first_pin WHERE member_id = ?",
                Long.class, member)).isEqualTo(1);
        assertNoServicePush(member);
    }

    @Test
    void PIN_등록이_회원락을_먼저_획득하면_경합한_배치는_유도_알림을_만들지_않는다() throws Exception {
        Long member = createMember();
        memberCommands.completeOnboarding(member, onboardingRequest());
        jdbc.update("UPDATE notification_onboarding SET reminder_due_at = clock_timestamp() WHERE member_id = ?", member);
        var registering = new CountDownLatch(1);
        var batchStarted = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var pinTransaction = executor.submit(() -> transactions.executeWithoutResult(status -> {
                memberInteractionLock.lock(java.util.List.of(member));
                registering.countDown();
                await(batchStarted);
                Long pin = createPin(member);
                events.publishEvent(new com.example.plimap.domain.pin.event.PinCreatedEvent(pin, member));
            }));
            var batch = executor.submit(() -> {
                await(registering);
                batchStarted.countDown();
                serviceNotifications.processBatch();
            });
            pinTransaction.get(10, TimeUnit.SECONDS);
            batch.get(10, TimeUnit.SECONDS);
        }
        assertThat(serviceTypes(member)).containsExactly("WELCOME");
    }

    @Test
    void 동일_회원의_동시_온보딩에서_환영_알림을_한_번만_생성한다() throws Exception {
        Long member = createMember();
        var start = new CountDownLatch(1);
        java.util.concurrent.Callable<Boolean> complete = () -> {
            await(start);
            try {
                memberCommands.completeOnboarding(member, onboardingRequest());
                return true;
            } catch (com.example.plimap.domain.member.exception.MemberException exception) {
                assertThat(exception.getErrorCode())
                        .isEqualTo(com.example.plimap.domain.member.exception.MemberErrorCode.ALREADY_ONBOARDED);
                return false;
            }
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(complete);
            var second = executor.submit(complete);
            start.countDown();
            assertThat(java.util.List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(serviceTypes(member)).containsExactly("WELCOME");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PIN_DISMISS", "PIN_LEGACY_PENALTY", "PIN_SANCTION", "MEMBER_DISMISS", "MEMBER_SANCTION"})
    void 관리자_신고_처리만_신고자에게_한번_인앱으로_알린다(String action) {
        Long reporter = createMember();
        Long owner = createMember();
        Long admin = createMember();
        Long pin = createPin(owner);
        Long report = transactions.execute(status -> {
            var source = entityManager.getReference(Member.class, reporter);
            var entry = action.startsWith("PIN")
                    ? Report.createPinReport(source, entityManager.getReference(Pin.class, pin), ReportCategory.OTHER, "테스트")
                    : Report.createMemberReport(source, entityManager.getReference(Member.class, owner), ReportCategory.OTHER, "테스트");
            entityManager.persist(entry);
            return entry.getId();
        });
        if (action.equals("PIN_DISMISS")) {
            jdbc.update("UPDATE pin SET report_count = 9 WHERE id = ?", pin);
            pinCommands.increaseReportCount(pin);
        }
        serviceNotifications.processBatch();
        assertThat(serviceTypes(reporter)).isEmpty();
        switch (action) {
            case "PIN_DISMISS" -> {
                adminCommands.reviewPinReport(admin, pin, false);
                adminCommands.reviewPinReport(admin, pin, false);
            }
            case "PIN_LEGACY_PENALTY" ->
                    adminCommands.processPinReport(admin, pin, true, ReportCategory.OTHER, "테스트", null);
            case "PIN_SANCTION" -> adminCommands.grantPinSanction(admin, pin, report, SuspensionPeriod.ONE_DAY);
            case "MEMBER_DISMISS" -> adminCommands.reviewProfileReport(admin, owner, false);
            case "MEMBER_SANCTION" ->
                    adminCommands.grantMemberSanction(admin, owner, SuspensionPeriod.ONE_DAY, ReportCategory.OTHER, "테스트");
            default -> throw new AssertionError(action);
        }
        serviceNotifications.processBatch();
        serviceNotifications.processBatch();
        assertThat(serviceTypes(reporter)).containsExactly("REPORT_RESOLVED");
        assertThat(serviceTypes(owner)).isEmpty();
        assertThat(jdbc.queryForObject("""
                SELECT reporter_id IS NULL FROM notification_report_resolution WHERE report_id = ?
                """, Boolean.class, report)).isTrue();
        assertNoServicePush(reporter);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {1, 100})
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void 탈퇴한_신고자의_기록을_소비하고_다음_정상_신고를_처리한다(
            int withdrawnReports, org.springframework.boot.test.system.CapturedOutput output) {
        Long withdrawn = createMember();
        Long reporter = createMember();
        jdbc.update("DELETE FROM member WHERE id = ?", withdrawn);
        long firstReport = Long.MAX_VALUE - 200;
        try {
            jdbc.update("""
                    INSERT INTO notification_report_resolution (report_id, reporter_id)
                    VALUES (?, ?)
                    """, firstReport + withdrawnReports, reporter);
            jdbc.update("""
                    INSERT INTO notification_report_resolution (report_id, reporter_id)
                    SELECT ? + n, ? FROM generate_series(0, ?) AS n
                    """, firstReport, withdrawn, withdrawnReports - 1);

            serviceNotifications.processBatch();
            serviceNotifications.processBatch();
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM notification_report_resolution
                    WHERE report_id BETWEEN ? AND ? AND reporter_id IS NOT NULL
                    """, Long.class, firstReport, firstReport + withdrawnReports)).isZero();
            assertThat(serviceTypes(reporter)).containsExactly("REPORT_RESOLVED");
            serviceNotifications.processBatch();
            assertThat(serviceTypes(reporter)).containsExactly("REPORT_RESOLVED");
            assertThat(output.getAll()).doesNotContain("UnexpectedRollbackException");
        } finally {
            jdbc.update("DELETE FROM notification_report_resolution WHERE report_id BETWEEN ? AND ?",
                    firstReport, firstReport + withdrawnReports);
        }
    }

    private MemberReqDTO.Onboarding onboardingRequest() {
        var request = new MemberReqDTO.Onboarding();
        org.springframework.test.util.ReflectionTestUtils.setField(request, "nickname",
                "신규" + UUID.randomUUID().toString().substring(0, 6));
        return request;
    }

    private java.util.List<String> serviceTypes(Long memberId) {
        return jdbc.queryForList("""
                SELECT type FROM notification WHERE recipient_id = ?
                  AND type IN ('WELCOME', 'FIRST_PIN_REMINDER', 'REPORT_RESOLVED') ORDER BY id
                """, String.class, memberId);
    }

    private void assertNoServicePush(Long memberId) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE recipient_id = ?",
                Long.class, memberId)).isZero();
    }

    @Test
    void 비활성화해도_최초_PIN은_기록하며_이미_생성된_첫저장을_회수한다() {
        org.mockito.Mockito.doReturn(saveWindow(false)).when(timeRepository).currentTime();
        Long owner = createMember();
        Long saver = createMember();
        Long other = createMember();
        Long pin = createPin(owner);
        Long place = jdbc.queryForObject("SELECT place_id FROM pin WHERE id = ?", Long.class, pin);
        org.springframework.test.util.ReflectionTestUtils.setField(firstPins, "enabled", false);
        try {
            registerFirstPin(pin);
            assertThat(jdbc.queryForObject("SELECT first_pin_id FROM place WHERE id = ?", Long.class, place))
                    .isEqualTo(pin);
            bookmarks.changeBookmark(saver, place, true);
            org.springframework.test.util.ReflectionTestUtils.setField(bookmarks, "enabled", false);
            bookmarks.changeBookmark(other, place, true);
            bookmarks.changeBookmark(other, place, false);
            bookmarks.changeBookmark(saver, place, false);
            assertThat(saveSteps(pin)).containsExactly(1);
            assertThat(jdbc.queryForList("SELECT withdrawal_reason FROM notification WHERE pin_id = ?", String.class, pin))
                    .containsExactly("SAVE_CANCELLED");
            assertThat(jdbc.queryForList("SELECT status FROM notification_push_outbox WHERE pin_id = ?", String.class, pin))
                    .containsExactly("CANCELLED");
            pinCommands.deletePin(members.findById(owner).orElseThrow(), pin);
            assertThat(jdbc.queryForObject("SELECT first_pin_state FROM place WHERE id = ?", String.class, place))
                    .isEqualTo("DISABLED");
        } finally {
            org.springframework.test.util.ReflectionTestUtils.setField(bookmarks, "enabled", true);
            org.springframework.test.util.ReflectionTestUtils.setField(firstPins, "enabled", true);
        }
    }

    @Test
    void 저장_푸시_후보_저장_실패시_북마크와_마일스톤과_인앱이_함께_롤백된다() {
        Long owner = createMember();
        Long saver = createMember();
        Long pin = createPin(owner);
        Long place = registerFirstPin(pin);
        org.mockito.Mockito.doReturn(saveWindow(false)).when(timeRepository).currentTime();
        jdbc.execute("""
                ALTER TABLE notification_push_outbox ADD CONSTRAINT test_reject_first_save_link
                CHECK (recipient_id <> %d OR type <> 'PIN_SAVED' OR notification_id IS NULL)
                """.formatted(owner));
        try {
            assertThatThrownBy(() -> bookmarks.changeBookmark(saver, place, true))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbc.execute("ALTER TABLE notification_push_outbox DROP CONSTRAINT test_reject_first_save_link");
        }
        assertThat(saveSteps(pin)).isEmpty();
        assertThat(saveNotifications(pin)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_bookmark WHERE place_id = ? AND member_id = ?",
                Long.class, place, saver)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE pin_id = ?", Long.class, pin))
                .isZero();
    }

    @Test
    void 저장은_탈퇴_신고정리가_잠근_PIN을_회원락_없이_기다린다() throws Exception {
        Long owner = createMember();
        Long saver = createMember();
        Long pin = createPin(owner);
        Long place = registerFirstPin(pin);
        var bookmark = new java.util.concurrent.atomic.AtomicReference<
                java.util.concurrent.Future<com.example.plimap.domain.place.dto.response.PlaceResponse.BookmarkResult>>();
        try (var executor = Executors.newSingleThreadExecutor()) {
            transactions.executeWithoutResult(status -> {
                jdbc.execute("SET LOCAL lock_timeout = '5s'");
                jdbc.update("UPDATE pin SET report_count = 1 WHERE id = ?", pin);
                int blocker = jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
                bookmark.set(executor.submit(() -> bookmarks.changeBookmark(saver, place, true)));
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                boolean waiting;
                do {
                    jdbc.execute("SELECT pg_stat_clear_snapshot()");
                    waiting = Boolean.TRUE.equals(jdbc.queryForObject("""
                            SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                            WHERE ? = ANY(pg_blocking_pids(pid))
                              AND query ~* 'FROM pin .*FOR NO KEY UPDATE'
                              AND query NOT ILIKE '%SKIP LOCKED%')
                            """, Boolean.class, blocker));
                    if (!waiting) {
                        java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
                    }
                } while (!waiting && System.nanoTime() < deadline);
                assertThat(waiting).as("PostgreSQL PIN 락 대기").isTrue();

                // 신고 정리와 같이 PIN 다음에 피신고 회원을 갱신해도 대기 중인 저장이 이 락을 잡고 있지 않다.
                assertThat(jdbc.update("UPDATE member SET report_count = 0 WHERE id = ?", owner)).isEqualTo(1);
            });
            assertThat(bookmark.get().get(10, TimeUnit.SECONDS).bookmarkedByMe()).isTrue();
        }
        assertThat(saveSteps(pin)).containsExactly(1);
    }

    @Test
    void 본인_저장을_제외하고_차단된_첫저장은_소진하며_누적에_포함한다() {
        Long owner = createMember();
        Long pin = createPin(owner);
        Long place = registerFirstPin(pin);
        Long blocked = createMember();
        memberCommands.block(owner, blocked);
        bookmarks.changeBookmark(owner, place, true);
        assertThat(saveSteps(pin)).isEmpty();
        bookmarks.changeBookmark(blocked, place, true);
        assertThat(saveSteps(pin)).containsExactly(1);
        assertThat(saveNotifications(pin)).isEmpty();
        for (int i = 0; i < 4; i++) {
            bookmarks.changeBookmark(createMember(), place, true);
        }
        assertThat(saveSteps(pin)).containsExactly(1, 5);
        assertThat(saveNotifications(pin)).containsExactly("PIN_SAVE_MILESTONE");
        assertThat(jdbc.queryForObject("SELECT actor_id IS NULL FROM notification WHERE pin_id = ?", Boolean.class, pin))
                .isTrue();
    }

    @Test
    void 첫저장_취소는_미읽음과_대기푸시를_회수하고_재저장으로_복원하지_않는다() {
        org.mockito.Mockito.doReturn(saveWindow(false)).when(timeRepository).currentTime();
        Long owner = createMember();
        Long actor = createMember();
        Long pin = createPin(owner);
        Long place = registerFirstPin(pin);
        bookmarks.changeBookmark(actor, place, true);
        bookmarks.changeBookmark(actor, place, true);
        assertThat(saveNotifications(pin)).containsExactly("PIN_SAVED");
        bookmarks.changeBookmark(actor, place, false);
        bookmarks.changeBookmark(actor, place, true);
        assertThat(saveSteps(pin)).containsExactly(1);
        assertThat(jdbc.queryForList("SELECT withdrawal_reason FROM notification WHERE pin_id = ?", String.class, pin))
                .containsExactly("SAVE_CANCELLED");
        assertThat(jdbc.queryForList("SELECT status FROM notification_push_outbox WHERE pin_id = ?", String.class, pin))
                .containsExactly("CANCELLED");
    }

    @Test
    void 숨김중에는_단계만_소진하고_해제후에는_새로운_단계부터_알린다() {
        Long owner = createMember();
        Long pin = createPin(owner);
        Long place = registerFirstPin(pin);
        jdbc.update("UPDATE pin SET report_count = 10 WHERE id = ?", pin);
        Long first = createMember();
        bookmarks.changeBookmark(first, place, true);
        assertThat(saveSteps(pin)).containsExactly(1);
        assertThat(saveNotifications(pin)).isEmpty();
        assertThat(jdbc.queryForList("SELECT id FROM notification_push_outbox WHERE pin_id = ?", Long.class, pin))
                .isEmpty();
        jdbc.update("UPDATE pin SET report_count = 0 WHERE id = ?", pin);
        bookmarks.changeBookmark(first, place, false);
        bookmarks.changeBookmark(first, place, true);
        assertThat(saveNotifications(pin)).isEmpty();
        for (int i = 0; i < 4; i++) {
            bookmarks.changeBookmark(createMember(), place, true);
        }
        assertThat(saveSteps(pin)).containsExactly(1, 5);
        assertThat(saveNotifications(pin)).containsExactly("PIN_SAVE_MILESTONE");
    }

    @Test
    void 입증된_기존_핀은_기존_저장으로_단계를_소진하고_삭제_후에는_재지정하지_않는다() {
        Long owner = createMember();
        Long pin = createPin(owner);
        Long place = jdbc.queryForObject("SELECT place_id FROM pin WHERE id = ?", Long.class, pin);
        jdbc.update("UPDATE place SET first_pin_state = 'LEGACY_PENDING' WHERE id = ?", place);
        transactions.executeWithoutResult(status -> firstPins.register(place, pin));
        assertThat(jdbc.queryForObject("SELECT first_pin_state FROM place WHERE id = ?", String.class, place))
                .isEqualTo("LEGACY_PENDING");
        for (int i = 0; i < 7; i++) {
            bookmarks.changeBookmark(createMember(), place, true);
        }
        assertThat(bookmarks.initializeVerifiedFirstPin(place, pin)).isTrue();
        assertThat(saveSteps(pin)).containsExactly(1, 5);
        assertThat(saveNotifications(pin)).isEmpty();
        for (int i = 0; i < 3; i++) {
            bookmarks.changeBookmark(createMember(), place, true);
        }
        assertThat(saveSteps(pin)).containsExactly(1, 5, 10);
        assertThat(saveNotifications(pin)).containsExactly("PIN_SAVE_MILESTONE");
        Long newOwner = createMember();
        Long replacement = transactions.execute(status -> {
            Pin original = entityManager.find(Pin.class, pin);
            Pin next = Pin.builder().member(entityManager.getReference(Member.class, newOwner))
                    .place(original.getPlace()).placeTrack(original.getPlaceTrack()).clipStartMs(0)
                    .introduction("후속 PIN").isFeedPublic(true).build();
            entityManager.persist(next);
            return next.getId();
        });
        pinCommands.deletePin(members.findById(owner).orElseThrow(), pin);
        transactions.executeWithoutResult(status -> firstPins.register(place, replacement));
        assertThat(jdbc.queryForObject("SELECT first_pin_state FROM place WHERE id = ?", String.class, place))
                .isEqualTo("DISABLED");
        assertThat(saveNotifications(pin)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void 저장_푸시_수신설정과_일일_한도는_인앱을_유지한다(boolean dailyLimit) {
        jdbc.update("UPDATE notification_push_outbox SET status = 'CANCELLED' WHERE status = 'PENDING'");
        Instant noon = saveWindow(false);
        org.mockito.Mockito.doReturn(noon).when(timeRepository).currentTime();
        Long owner = createMember();
        Long pin = createPin(owner);
        Long place = registerFirstPin(pin);
        if (!dailyLimit) {
            settings.updateSettings(owner, new NotificationSettingsRequest(false, null, false));
        }
        bookmarks.changeBookmark(createMember(), place, true);
        assertThat(saveNotifications(pin)).containsExactly("PIN_SAVED");
        var candidates = jdbc.queryForList("SELECT id FROM notification_push_outbox WHERE pin_id = ?", Long.class, pin);
        if (!dailyLimit) {
            assertThat(candidates).isEmpty();
            return;
        }
        assertThat(candidates).hasSize(1);
        UUID session = sessions.create(owner, Duration.ofDays(1));
        sessions.register(owner, session, "mock-save-" + UUID.randomUUID());
        jdbc.update("""
                INSERT INTO notification_push_admission (member_id, quota_date, outbox_id, admitted_at)
                SELECT ?, ?::date, nextval(pg_get_serial_sequence('notification_push_outbox', 'id')), clock_timestamp()
                FROM generate_series(1, 10)
                """, owner, noon.atZone(java.time.ZoneId.of("Asia/Seoul")).toLocalDate().toString());
        jdbc.update("UPDATE notification_push_outbox SET available_at = clock_timestamp() - interval '1 second' WHERE id = ?",
                candidates.getFirst());
        var sender = org.mockito.Mockito.mock(FcmSendService.class);
        new NotificationPushWorker(deliveries, sender, sessions, transactions, admissions).poll();
        verifyNoInteractions(sender);
        assertThat(jdbc.queryForObject("SELECT admission_block_reason FROM notification_push_outbox WHERE id = ?",
                String.class, candidates.getFirst())).isEqualTo("DAILY_LIMIT");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3})
    void 야간_같은_PIN의_저장_단계는_독립된_알림으로_발송한다(int eligible) {
        jdbc.update("UPDATE notification_push_outbox SET status = 'CANCELLED' WHERE status = 'PENDING'");
        Instant night = saveWindow(true);
        org.mockito.Mockito.doReturn(night).when(timeRepository).currentTime();
        Long owner = createMember();
        Long pin = createPin(owner);
        Long place = registerFirstPin(pin);
        for (int i = 0; i < 10; i++) {
            bookmarks.changeBookmark(createMember(), place, true);
        }
        assertThat(saveSteps(pin)).containsExactly(1, 5, 10);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM notification_push_outbox WHERE pin_id = ? AND digest_parent_id IS NOT NULL
                """, Long.class, pin)).isEqualTo(3);
        jdbc.update("""
                UPDATE notification SET read_at = clock_timestamp()
                WHERE id IN (SELECT id FROM notification WHERE pin_id = ? ORDER BY id LIMIT ?)
                """, pin, 3 - eligible);
        Long parent = jdbc.queryForObject("""
                SELECT DISTINCT digest_parent_id FROM notification_push_outbox WHERE pin_id = ?
                """, Long.class, pin);
        UUID session = sessions.create(owner, Duration.ofDays(1));
        sessions.register(owner, session, "mock-save-" + UUID.randomUUID());
        Instant release = com.example.plimap.domain.notification.service.NotificationPushNightPolicy.releaseAt(night).orElseThrow();
        org.mockito.Mockito.doReturn(release).when(timeRepository).currentTime();
        jdbc.update("UPDATE notification_push_outbox SET available_at = clock_timestamp() - interval '1 second' WHERE id = ?", parent);
        var sender = org.mockito.Mockito.mock(FcmSendService.class);
        new NotificationPushWorker(deliveries, sender, sessions, transactions, admissions).poll();
        if (eligible == 0) {
            verifyNoInteractions(sender);
        } else if (eligible == 1) {
            verify(sender).send(any(), eq("PLIMAP"), eq("내 핀을 10명이 저장했어요 📌"),
                    org.mockito.ArgumentMatchers.argThat(data -> "PIN_SAVE_MILESTONE".equals(data.get("type"))
                            && "PIN_DETAIL".equals(data.get("landing")) && !data.containsKey("saveCount")));
        } else {
            verify(sender).send(any(), eq("PLIMAP"), eq("밤사이 새 소식 " + eligible + "개가 도착했어요."),
                    org.mockito.ArgumentMatchers.argThat(data -> "NIGHT_DIGEST".equals(data.get("type"))
                            && Integer.toString(eligible).equals(data.get("count"))));
        }
    }

    @Test
    void 동시_저장에서도_첫_단계와_다섯명_단계가_한번씩_생성된다() throws Exception {
        Long owner = createMember();
        Long pin = createPin(owner);
        Long place = registerFirstPin(pin);
        var savers = java.util.stream.IntStream.range(0, 6).mapToObj(i -> createMember()).toList();
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(6)) {
            var requests = savers.stream().map(actor -> executor.submit(() -> {
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("동시 저장 요청 시작 시간 초과");
                }
                return bookmarks.changeBookmark(actor, place, true);
            })).toList();
            start.countDown();
            for (var request : requests) {
                assertThat(request.get(10, TimeUnit.SECONDS).bookmarkedByMe()).isTrue();
            }
        }
        assertThat(saveSteps(pin)).containsExactly(1, 5);
        assertThat(saveNotifications(pin)).containsExactly("PIN_SAVED", "PIN_SAVE_MILESTONE");
    }

    @Test
    void 최초_PIN_전에_만들어진_장소_저장은_등록할_때_조용히_소진한다() {
        Long owner = createMember();
        Long pin = createPin(owner);
        Long place = jdbc.queryForObject("SELECT place_id FROM pin WHERE id = ?", Long.class, pin);
        bookmarks.changeBookmark(createMember(), place, true);
        assertThat(saveSteps(pin)).isEmpty();
        registerFirstPin(pin);
        assertThat(saveSteps(pin)).containsExactly(1);
        assertThat(saveNotifications(pin)).isEmpty();
    }

    @Test
    void 저장과_최초_PIN_삭제가_동시_실행되어도_북마크만_남는다() throws Exception {
        Long owner = createMember();
        Long actor = createMember();
        Long pin = createPin(owner);
        Long place = registerFirstPin(pin);
        Member currentOwner = members.findById(owner).orElseThrow();
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var save = executor.submit(() -> {
                await(start);
                return bookmarks.changeBookmark(actor, place, true);
            });
            var delete = executor.submit(() -> {
                await(start);
                pinCommands.deletePin(currentOwner, pin);
            });
            start.countDown();
            assertThat(save.get(10, TimeUnit.SECONDS).bookmarkedByMe()).isTrue();
            delete.get(10, TimeUnit.SECONDS);
        }
        assertThat(saveNotifications(pin)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT first_pin_state FROM place WHERE id = ?", String.class, place))
                .isEqualTo("DISABLED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_bookmark WHERE place_id = ? AND member_id = ?",
                Long.class, place, actor)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE pin_id = ? AND status = 'PENDING'",
                Long.class, pin)).isZero();
    }

    private Instant saveWindow(boolean night) {
        return Instant.now().atZone(java.time.ZoneId.of("Asia/Seoul")).toLocalDate()
                .plusDays(1).atTime(night ? 22 : 12, 0).atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant();
    }

    private Long registerFirstPin(Long pin) {
        Long place = jdbc.queryForObject("SELECT place_id FROM pin WHERE id = ?", Long.class, pin);
        transactions.executeWithoutResult(status -> firstPins.register(place, pin));
        return place;
    }

    private java.util.List<Integer> saveSteps(Long pin) {
        return jdbc.queryForList("SELECT step FROM pin_save_milestone WHERE pin_id = ? ORDER BY step", Integer.class, pin);
    }

    private java.util.List<String> saveNotifications(Long pin) {
        return jdbc.queryForList("SELECT type FROM notification WHERE pin_id = ? ORDER BY id", String.class, pin);
    }

    @ParameterizedTest
    @ValueSource(longs = {-3600, 3600})
    void 팔로우와_핀생성_알림은_커밋직후_앱시계와_무관하게_전체읽음된다(long offset) {
        // given
        Long author = createMember();
        Long follower = createMember();
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.now().plusSeconds(offset));
        memberCommands.follow(follower, author);
        Long pin = createPin(author);
        notifications.createPinCreatedNotifications(pin, author);
        // when: 생성 트랜잭션들은 이미 커밋되어 있다.
        org.mockito.Mockito.doAnswer(call -> databaseTime()).when(timeRepository).currentTime();
        Instant authorReadThrough = readService.markAllRead(author);
        Instant followerReadThrough = readService.markAllRead(follower);
        // then
        assertThat(queries.countUnread(author)).isZero();
        assertThat(queries.countUnread(follower)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification WHERE recipient_id = ? AND type = 'FOLLOW' AND read_at = ?::timestamptz AND created_at <= read_at",
                Long.class, author, authorReadThrough.toString())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification WHERE recipient_id = ? AND type = 'PIN_CREATED' AND read_at = ?::timestamptz AND created_at <= read_at",
                Long.class, follower, followerReadThrough.toString())).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1})
    void 회수된_팔로우_알림은_보관_경계와_무관하게_새_알림으로_대체한다(long elapsedMicros) {
        // given
        Long recipient = createMember();
        Long actor = createMember();
        memberCommands.follow(actor, recipient);
        Long original = queries.findNotifications(recipient, null, 10).data().getFirst().notificationId();
        Instant now = timeRepository.currentTime();
        org.mockito.Mockito.doReturn(now).when(timeRepository).currentTime();
        Instant created = now.minus(Duration.ofDays(30)).minusNanos(elapsedMicros * 1000);
        jdbc.update("UPDATE notification SET created_at = ?::timestamptz WHERE id = ?", created.toString(), original);
        org.mockito.Mockito.when(clock.instant()).thenReturn(now);
        memberCommands.unfollow(actor, recipient);
        org.mockito.Mockito.clearInvocations(sse);

        // when
        memberCommands.follow(actor, recipient);

        // then
        var visible = queries.findNotifications(recipient, null, 10).data();
        assertThat(visible).hasSize(1);
        assertThat(visible.getFirst().notificationId()).isNotEqualTo(original);
        assertThat(queries.countUnread(recipient)).isEqualTo(1);
        assertThat(outboxCount(recipient, "PENDING")).isZero();
        var emitted = org.mockito.ArgumentCaptor.forClass(NotificationResponse.Item.class);
        verify(sse).sendToMember(eq(recipient), eq("notification"), emitted.capture());
        assertThat(emitted.getValue().notificationId()).isEqualTo(visible.getFirst().notificationId());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification WHERE id = ?", Long.class, original)).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void 만료알림의_물리삭제_여부와_무관하게_새_인앱을_만들고_푸시를_억제한다(boolean physicallyDeleted) {
        // given
        Long recipient = createMember();
        Long actor = createMember();
        memberCommands.follow(actor, recipient);
        Long original = queries.findNotifications(recipient, null, 10).data().getFirst().notificationId();
        jdbc.update("UPDATE notification SET created_at = clock_timestamp() - interval '31 days', read_at = clock_timestamp() WHERE id = ?", original);
        memberCommands.unfollow(actor, recipient);
        if (physicallyDeleted) {
            jdbc.update("DELETE FROM notification WHERE id = ?", original);
        }

        // when
        memberCommands.follow(actor, recipient);

        // then
        var visible = queries.findNotifications(recipient, null, 10).data();
        assertThat(visible).hasSize(1);
        assertThat(visible.getFirst().notificationId()).isNotEqualTo(original);
        assertThat(visible.getFirst().read()).isFalse();
        assertThat(outboxCount(recipient, "PENDING")).isZero();
    }

    @Test
    void 기존_및_신규_회원의_설정_기본값은_ON이며_부분변경은_다른_설정을_유지한다() {
        // given
        Long existing = createMember();
        jdbc.update("INSERT INTO notification_settings (member_id) VALUES (?)", existing);
        Long fresh = createMember();

        // when / then
        for (Long member : java.util.List.of(existing, fresh)) {
            assertThat(settingsQuery.getSettings(member).likeAndSaveEnabled()).isTrue();
            assertThat(settingsQuery.getSettings(member).followEnabled()).isTrue();
            settings.updateSettings(member, new NotificationSettingsRequest(false, null, false));
            assertThat(settingsQuery.getSettings(member).likeAndSaveEnabled()).isFalse();
            assertThat(settingsQuery.getSettings(member).followEnabled()).isTrue();
        }
    }

    @Test
    void 좋아요_OFF는_인앱과_SSE를_유지하고_팔로우_푸시는_허용한다() {
        // given
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        settings.updateSettings(recipient, new NotificationSettingsRequest(false, null, false));

        // when
        projectLikeAt(pin, recipient, actor, testDaytime().toString());
        projectFollowAt(recipient, actor, testDaytime());

        // then
        assertThat(notificationCount(recipient)).isEqualTo(2);
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT type FROM notification_push_outbox WHERE recipient_id = ? AND status = 'PENDING'", String.class, recipient)).containsExactly("FOLLOW");
        verify(sse, times(2)).sendToMember(eq(recipient), eq("notification"), any());
    }

    @Test
    void 팔로우_OFF는_좋아요_및_필수_후보를_제한하지_않는다() {
        // given
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        settings.updateSettings(recipient, new NotificationSettingsRequest(null, false, false));

        // when
        projectFollowAt(recipient, actor, testDaytime());
        projectLikeAt(pin, recipient, actor, testDaytime().toString());
        transactions.executeWithoutResult(tx -> outbox.enqueue(UUID.randomUUID().toString(), UUID.randomUUID(),
                NotificationChannelPolicy.SUSPENSION, recipient, null, null));

        // then
        assertThat(jdbc.queryForList("SELECT type FROM notification_push_outbox WHERE recipient_id = ? AND status = 'PENDING'", String.class, recipient))
                .containsExactlyInAnyOrder("PIN_LIKED", "SUSPENSION");
        assertThat(notificationCount(recipient)).isEqualTo(2);
        settings.updateSettings(recipient, new NotificationSettingsRequest(false, false, false));
        transactions.executeWithoutResult(tx -> outbox.enqueue(UUID.randomUUID().toString(), UUID.randomUUID(),
                NotificationChannelPolicy.SUSPENSION, recipient, null, null));
        assertThat(jdbc.queryForList("SELECT type FROM notification_push_outbox WHERE recipient_id = ? AND status = 'PENDING'", String.class, recipient))
                .containsExactlyInAnyOrder("PIN_LIKED", "SUSPENSION", "SUSPENSION");
    }

    @Test
    void 야간OFF_발생후_ON도_원본과_묶음을_보존하고_필수후보는_별도_예약한다() {
        // given
        Long recipient = createMember();
        Long actor = createMember();
        settings.updateSettings(recipient, new NotificationSettingsRequest(null, false, false));
        var zone = java.time.ZoneId.of("Asia/Seoul");
        Instant night = databaseTime().atZone(zone).toLocalDate().atTime(21, 0).atZone(zone).toInstant();
        org.mockito.Mockito.doReturn(night).when(timeRepository).currentTime();
        org.mockito.Mockito.when(clock.instant()).thenReturn(night.minusSeconds(9 * 3600));
        // when
        projectFollowAt(recipient, actor, night);
        transactions.executeWithoutResult(tx -> outbox.enqueue(UUID.randomUUID().toString(), UUID.randomUUID(),
                NotificationChannelPolicy.SUSPENSION, recipient, null, null));
        settings.updateSettings(recipient, new NotificationSettingsRequest(null, true, false));
        // then
        assertThat(notificationCount(recipient)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM notification_push_outbox source
                JOIN notification_push_outbox parent ON parent.id = source.digest_parent_id
                WHERE source.recipient_id = ? AND source.type = 'FOLLOW' AND source.notification_id IS NOT NULL
                  AND source.status = 'PENDING' AND parent.type = 'NIGHT_DIGEST'
                """, Long.class, recipient)).isEqualTo(1);
        Instant release = com.example.plimap.domain.notification.service.NotificationPushNightPolicy.releaseAt(night).orElseThrow();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM notification_push_outbox WHERE recipient_id = ? AND type = 'SUSPENSION'
                    AND digest_parent_id IS NULL AND available_at = ? AND expires_at = ?
                """, Long.class, recipient, release.atOffset(java.time.ZoneOffset.UTC),
                release.plusSeconds(13 * 3600).atOffset(java.time.ZoneOffset.UTC))).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"1,NEW", "1,OPEN", "1,FROZEN", "7200,NEW", "7201,NEW", "86401,NEW"})
    void 지연된_야간_팔로우는_원래_묶음과_마감을_따른다(long delay, String parentState) {
        Long recipient = createMember();
        Long actor = createMember();
        Instant release = nextTestMorning();
        Instant occurred = release.minusSeconds(1);
        if (!parentState.equals("NEW")) {
            seedNightParent(recipient, release, parentState.equals("FROZEN"));
        }
        org.mockito.Mockito.doReturn(release.plusSeconds(delay)).when(timeRepository).currentTime();
        UUID eventId = projectFollowAt(recipient, actor, occurred);

        assertThat(notificationCount(recipient)).isEqualTo(1);
        verify(sse).sendToMember(eq(recipient), eq("notification"), any());
        boolean joined = delay < 7200 && !parentState.equals("FROZEN");
        assertThat(jdbc.queryForObject("SELECT status FROM notification_push_outbox WHERE event_id = ?",
                String.class, eventId)).isEqualTo(joined ? "PENDING" : delay >= 7200 ? "EXPIRED" : "CANCELLED");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM notification_push_outbox source JOIN notification_push_outbox parent
                    ON parent.id = source.digest_parent_id
                WHERE source.event_id = ? AND parent.available_at = ? AND parent.expires_at = ?
                """, Long.class, eventId, release.atOffset(java.time.ZoneOffset.UTC),
                release.plusSeconds(7200).atOffset(java.time.ZoneOffset.UTC))).isEqualTo(joined ? 1L : 0L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE recipient_id = ? AND type = 'NIGHT_DIGEST'",
                Long.class, recipient)).isEqualTo(joined || parentState.equals("FROZEN") ? 1L : 0L);
    }

    @Test
    void 지연된_야간_좋아요는_OFF기간에_발생해도_주간_재활성화_검사를_적용하지_않는다() {
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        Instant release = nextTestMorning();
        settings.updateSettings(recipient, new NotificationSettingsRequest(false, null, false));
        org.mockito.Mockito.doReturn(release.plusSeconds(1)).when(timeRepository).currentTime();
        settings.updateSettings(recipient, new NotificationSettingsRequest(true, null, false));
        jdbc.update("UPDATE notification_settings SET like_and_save_enabled_since = ? WHERE member_id = ?",
                release.atOffset(java.time.ZoneOffset.UTC), recipient);

        UUID eventId = projectLikeAt(pin, recipient, actor, release.minusSeconds(1).toString());

        assertThat(notificationCount(recipient)).isEqualTo(1);
        verify(sse).sendToMember(eq(recipient), eq("notification"), any());
        assertThat(jdbc.queryForObject("SELECT digest_parent_id IS NOT NULL FROM notification_push_outbox WHERE event_id = ?",
                Boolean.class, eventId)).isTrue();
    }

    @Test
    void 주간_발생_이벤트는_야간에_처리돼도_기존_설정_검사를_적용한다() {
        Long recipient = createMember();
        Long actor = createMember();
        Instant release = nextTestMorning();
        Instant daytime = release.minusSeconds(20 * 3600);
        settings.updateSettings(recipient, new NotificationSettingsRequest(null, false, false));
        org.mockito.Mockito.doReturn(release.minusSeconds(1)).when(timeRepository).currentTime();

        UUID eventId = projectFollowAt(recipient, actor, daytime);

        assertThat(notificationCount(recipient)).isEqualTo(1);
        assertThat(candidateCount(eventId)).isZero();
        verify(sse).sendToMember(eq(recipient), eq("notification"), any());
    }

    @Test
    void 묶음_확정_트랜잭션을_기다린_지연_원본은_편입되지_않는다() throws Exception {
        Long recipient = createMember();
        Long actor = createMember();
        Instant release = nextTestMorning();
        Long parent = seedNightParent(recipient, release, false);
        org.mockito.Mockito.doReturn(release.plusSeconds(1)).when(timeRepository).currentTime();
        CountDownLatch started = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = new java.util.concurrent.atomic.AtomicReference<java.util.concurrent.Future<UUID>>();
            transactions.executeWithoutResult(tx -> {
                jdbc.update("UPDATE notification_push_outbox SET deliveries_initialized = true WHERE id = ?", parent);
                pending.set(executor.submit(() -> {
                    started.countDown();
                    return projectFollowAt(recipient, actor, release.minusSeconds(1));
                }));
                await(started);
                org.assertj.core.api.Assertions.assertThatThrownBy(() -> pending.get().get(200, TimeUnit.MILLISECONDS))
                        .isInstanceOf(java.util.concurrent.TimeoutException.class);
            });
            UUID eventId = pending.get().get(10, TimeUnit.SECONDS);
            assertThat(jdbc.queryForObject("""
                    SELECT status = 'CANCELLED' AND digest_parent_id IS NULL
                    FROM notification_push_outbox WHERE event_id = ?
                    """, Boolean.class, eventId)).isTrue();
        }
        assertThat(notificationCount(recipient)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE recipient_id = ? AND type = 'NIGHT_DIGEST'",
                Long.class, recipient)).isEqualTo(1);
    }

    private Instant testDaytime() {
        var zone = java.time.ZoneId.of("Asia/Seoul");
        return databaseTime().atZone(zone).toLocalDate().atTime(12, 0).atZone(zone).toInstant();
    }

    private Instant nextTestMorning() {
        var zone = java.time.ZoneId.of("Asia/Seoul");
        return databaseTime().atZone(zone).toLocalDate().plusDays(1).atTime(8, 0).atZone(zone).toInstant();
    }

    private Long seedNightParent(Long recipient, Instant release, boolean frozen) {
        return jdbc.queryForObject("""
                INSERT INTO notification_push_outbox (recipient_id, type, event_id, deduplication_key,
                    available_at, expires_at, status, created_at, updated_at, deliveries_initialized)
                VALUES (?, 'NIGHT_DIGEST', gen_random_uuid(), ?, ?, ?, 'PENDING', clock_timestamp(), clock_timestamp(), ?)
                RETURNING id
                """, Long.class, recipient, "NIGHT_DIGEST:" + recipient + ":" + release,
                release.atOffset(java.time.ZoneOffset.UTC), release.plusSeconds(7200).atOffset(java.time.ZoneOffset.UTC), frozen);
    }

    private UUID projectFollowAt(Long recipient, Long actor, Instant occurred) {
        UUID eventId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO member_follow (follower_id, following_id, notification_event_id, notification_event_at)
                VALUES (?, ?, ?, ?)
                """, actor, recipient, eventId, occurred.atOffset(java.time.ZoneOffset.UTC));
        notifications.createFollowNotification(recipient, actor, eventId);
        return eventId;
    }

    @Test
    void OFF기간_이벤트의_지연처리는_ON_이후에도_푸시후보를_생성하지_않는다() {
        // given
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        settings.updateSettings(recipient, new NotificationSettingsRequest(false, null, false));
        Instant occurred = testDaytime().minusSeconds(86400);
        settings.updateSettings(recipient, new NotificationSettingsRequest(true, null, false));

        // when
        projectLikeAt(pin, recipient, actor, occurred.toString());
        settings.updateSettings(recipient, new NotificationSettingsRequest(true, null, false));

        // then
        assertThat(notificationCount(recipient)).isEqualTo(1);
        assertThat(outboxCount(recipient, "PENDING")).isZero();
        projectLikeAt(pin, recipient, createMember(), testDaytime().plusSeconds(86400).toString());
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"-3600,PIN_LIKED", "3600,PIN_LIKED", "-3600,FOLLOW", "3600,FOLLOW"})
    void 앱시계_오차와_무관하게_DB시각으로_지연이벤트를_차단하고_정상이벤트를_허용한다(
            long appOffsetSeconds, NotificationChannelPolicy type) {
        // given
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        org.mockito.Mockito.when(clock.instant()).thenAnswer(call -> Instant.now().plusSeconds(appOffsetSeconds));
        settings.updateSettings(recipient, new NotificationSettingsRequest(false, false, false));
        UUID delayedEvent = UUID.randomUUID();
        Instant daytimeBefore = testDaytime().minusSeconds(86400);
        if (type == NotificationChannelPolicy.PIN_LIKED) {
            jdbc.update("INSERT INTO pin_like (pin_id, member_id, notification_event_id, created_at) VALUES (?, ?, ?, ?)",
                    pin, actor, delayedEvent, daytimeBefore.atOffset(java.time.ZoneOffset.UTC));
        } else {
            insertFollow(recipient, actor, delayedEvent);
            jdbc.update("UPDATE member_follow SET notification_event_at = ? WHERE notification_event_id = ?",
                    daytimeBefore.atOffset(java.time.ZoneOffset.UTC), delayedEvent);
        }
        Instant beforeOn = databaseTime();

        // when
        settings.updateSettings(recipient, new NotificationSettingsRequest(true, true, false));
        Instant afterOn = databaseTime();
        var enabled = settingsRepository.find(recipient);
        if (type == NotificationChannelPolicy.PIN_LIKED) {
            notifications.createPinLikedNotification(recipient, actor, pin, delayedEvent);
        } else {
            notifications.createFollowNotification(recipient, actor, delayedEvent);
        }

        // then
        assertThat(enabled.likeAndSaveEnabledSince()).isBetween(beforeOn, afterOn);
        assertThat(enabled.followEnabledSince()).isEqualTo(enabled.likeAndSaveEnabledSince());
        assertThat(notificationCount(recipient)).isEqualTo(1);
        assertThat(candidateCount(delayedEvent)).isZero();
        Long freshActor = createMember();
        if (type == NotificationChannelPolicy.PIN_LIKED) {
            projectLikeAt(pin, recipient, freshActor, testDaytime().plusSeconds(86400).toString());
        } else {
            projectFollowAt(recipient, freshActor, testDaytime().plusSeconds(86400));
        }
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);
        settings.updateSettings(recipient, new NotificationSettingsRequest(true, true, false));
        assertThat(settingsRepository.find(recipient).likeAndSaveEnabledSince()).isEqualTo(enabled.likeAndSaveEnabledSince());
        assertThat(settingsRepository.find(recipient).followEnabledSince()).isEqualTo(enabled.followEnabledSince());
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1})
    void DB_재활성화_직전은_차단하고_동일시각과_이후는_허용한다(long deltaMicros) {
        // given
        Long recipient = createMember();
        settings.updateSettings(recipient, new NotificationSettingsRequest(false, false, false));
        settings.updateSettings(recipient, new NotificationSettingsRequest(true, true, false));
        Instant since = settingsRepository.find(recipient).likeAndSaveEnabledSince();

        // when / then
        for (var type : java.util.List.of(NotificationChannelPolicy.PIN_LIKED, NotificationChannelPolicy.FOLLOW)) {
            assertThat(settingsRepository.allows(recipient, type, since.plusNanos(deltaMicros * 1000)))
                    .isEqualTo(deltaMicros >= 0);
        }
    }

    @Test
    void 회원잠금_대기후_트랜잭션_시작시각이_아닌_DB현재시각을_사용한다() throws Exception {
        // given
        Long recipient = createMember();
        settings.updateSettings(recipient, new NotificationSettingsRequest(false, false, false));
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch transactionStarted = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var blocker = executor.submit(() -> transactions.executeWithoutResult(tx -> {
                jdbc.queryForObject("SELECT id FROM member WHERE id = ? FOR NO KEY UPDATE", Long.class, recipient);
                held.countDown();
                await(release);
            }));
            try {
                await(held);
                var enable = executor.submit(() -> transactions.execute(tx -> {
                    jdbc.queryForObject("SELECT CURRENT_TIMESTAMP", java.time.OffsetDateTime.class);
                    transactionStarted.countDown();
                    return settings.updateSettings(recipient, new NotificationSettingsRequest(true, true, false));
                }));
                await(transactionStarted);
                Instant beforeRelease = databaseTime();

                // when
                release.countDown();
                blocker.get(10, TimeUnit.SECONDS);
                enable.get(10, TimeUnit.SECONDS);

                // then
                assertThat(settingsRepository.find(recipient).likeAndSaveEnabledSince()).isAfterOrEqualTo(beforeRelease);
            } finally {
                release.countDown();
            }
        }
    }

    private Instant databaseTime() {
        return jdbc.queryForObject("SELECT clock_timestamp()", java.time.OffsetDateTime.class).toInstant();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void 설정_OFF와_좋아요가_경합하면_기존_후보는_발송직전까지_보존한다(boolean offFirst) throws Exception {
        // given
        Long recipient = createMember();
        Long actor = createMember();
        Long pin = createPin(recipient);
        Runnable disable = () -> settings.updateSettings(recipient, new NotificationSettingsRequest(false, null, false));
        Runnable like = () -> like(pin, actor);

        // when
        raceAfterMutation(offFirst ? disable : like, offFirst ? like : disable);

        // then
        assertThat(notificationCount(recipient)).isEqualTo(1);
        Instant occurred = jdbc.queryForObject("SELECT created_at FROM pin_like WHERE pin_id = ? AND member_id = ?",
                java.time.OffsetDateTime.class, pin, actor).toInstant();
        if (com.example.plimap.domain.notification.service.NotificationPushNightPolicy.releaseAt(occurred).isPresent()) {
            assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);
        } else {
            assertThat(outboxCount(recipient, "PENDING")).isBetween(0, offFirst ? 0 : 1);
        }
        assertThat(outboxCount(recipient, "CANCELLED")).isZero();
        assertThat(settingsQuery.getSettings(recipient).likeAndSaveEnabled()).isFalse();
    }

    @Test
    void 두_설정의_동시_부분변경은_서로의_값을_유실하지_않는다() throws Exception {
        // given
        Long recipient = createMember();

        // when
        race(() -> settings.updateSettings(recipient, new NotificationSettingsRequest(false, null, false)),
                () -> settings.updateSettings(recipient, new NotificationSettingsRequest(null, false, false)));

        // then
        assertThat(settingsQuery.getSettings(recipient).likeAndSaveEnabled()).isFalse();
        assertThat(settingsQuery.getSettings(recipient).followEnabled()).isFalse();
    }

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
    void 언팔로우_롤백은_알림과_후보를_되돌리고_24시간_내_재팔로우는_새_알림을_만든다() {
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
                .singleElement().satisfies(item -> assertThat(item.notificationId()).isNotEqualTo(original));
        assertThat(outboxCount(recipient, "PENDING")).isZero();

        memberCommands.unfollow(actor, recipient);
        jdbc.update("UPDATE notification_follow_history SET unfollowed_at = clock_timestamp() - interval '25 hours' "
                + "WHERE recipient_id = ? AND actor_id = ?", recipient, actor);
        memberCommands.follow(actor, recipient);
        assertThat(queries.findNotifications(recipient, null, 10).data()).singleElement()
                .satisfies(item -> assertThat(item.notificationId()).isNotEqualTo(original));
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1})
    void 재팔로우_발생시각이_언팔로우로부터_24시간_이내면_푸시를_억제한다(long elapsedMicros) {
        Long recipient = createMember();
        Long actor = createMember();
        memberCommands.follow(actor, recipient);
        Long original = queries.findNotifications(recipient, null, 10).data().getFirst().notificationId();
        memberCommands.unfollow(actor, recipient);
        transactions.executeWithoutResult(status -> {
            memberCommands.follow(actor, recipient);
            jdbc.update("""
                    UPDATE notification_follow_history h
                    SET unfollowed_at = f.notification_event_at - interval '24 hours' - ? * interval '1 microsecond'
                    FROM member_follow f
                    WHERE h.recipient_id = ? AND h.actor_id = ?
                      AND f.following_id = h.recipient_id AND f.follower_id = h.actor_id
                    """, elapsedMicros, recipient, actor);
        });
        assertThat(queries.findNotifications(recipient, null, 10).data()).singleElement()
                .satisfies(item -> assertThat(item.notificationId()).isNotEqualTo(original));
        assertThat(outboxCount(recipient, "PENDING")).isEqualTo(elapsedMicros > 0 ? 1 : 0);
        assertThat(outboxCount(recipient, "CANCELLED")).isEqualTo(1);
    }

    @Test
    void 재팔로우_신규_알림이_좋아요보다_위에_표시되고_기존_푸시는_취소상태를_유지한다() {
        Long recipient = createMember();
        Long actor = createMember();
        memberCommands.follow(actor, recipient);
        var original = queries.findNotifications(recipient, null, 10).data().getFirst();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE notification_id = ?",
                Long.class, original.notificationId())).isEqualTo(1);
        memberCommands.unfollow(actor, recipient);
        like(createPin(recipient), createMember());
        var like = queries.findNotifications(recipient, null, 10).data().getFirst();
        assertThat(like.type()).isEqualTo(NotificationType.PIN_LIKED);
        org.mockito.Mockito.clearInvocations(sse);

        memberCommands.follow(actor, recipient);

        var firstPage = queries.findNotifications(recipient, null, 1);
        var refollow = firstPage.data().getFirst();
        assertThat(refollow.type()).isEqualTo(NotificationType.FOLLOW);
        assertThat(refollow.notificationId()).isNotEqualTo(original.notificationId());
        assertThat(refollow.createdAt()).isAfter(original.createdAt()).isAfter(like.createdAt());
        assertThat(firstPage.hasNext()).isTrue();
        assertThat(queries.findNotifications(recipient, firstPage.nextCursor(), 1).data())
                .extracting(NotificationResponse.Item::notificationId).containsExactly(like.notificationId());
        verify(sse).sendToMember(eq(recipient), eq("notification"), eq(refollow));

        for (int i = 0; i < 2; i++) {
            memberCommands.unfollow(actor, recipient);
            memberCommands.follow(actor, recipient);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification WHERE recipient_id = ? AND type = 'FOLLOW'",
                Long.class, recipient)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM notification_push_outbox
                WHERE recipient_id = ? AND type = 'FOLLOW' AND status = 'CANCELLED' AND notification_id IS NULL
                """, Long.class, recipient)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM notification_push_outbox WHERE recipient_id = ? AND type = 'FOLLOW'
                """, Long.class, recipient)).isEqualTo(1);
    }

    @Test
    void 읽은_팔로우_알림은_24시간_내_재팔로우에도_그대로_유지한다() {
        Long recipient = createMember();
        Long actor = createMember();
        memberCommands.follow(actor, recipient);
        Long original = queries.findNotifications(recipient, null, 10).data().getFirst().notificationId();
        readService.markRead(recipient, original);
        memberCommands.unfollow(actor, recipient);
        org.mockito.Mockito.clearInvocations(sse);

        memberCommands.follow(actor, recipient);

        assertThat(queries.findNotifications(recipient, null, 10).data()).singleElement()
                .satisfies(item -> {
                    assertThat(item.notificationId()).isEqualTo(original);
                    assertThat(item.read()).isTrue();
                });
        assertThat(outboxCount(recipient, "PENDING")).isZero();
        org.mockito.Mockito.verifyNoInteractions(sse);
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
        UUID previous = projectLikeAt(pin, recipient, actor, "2026-12-12T11:00:00Z");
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
                .singleElement().satisfies(item -> assertThat(item.notificationId()).isNotEqualTo(original));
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
        projectLikeAt(pin, owner, actor, "2026-12-12T11:00:00Z");
        jdbc.update("UPDATE pin SET like_count = like_count + 1 WHERE id = ?", pin);
    }
    private void like(Long pin, Long actor) {
        pinCommands.createPinLike(members.findById(actor).orElseThrow(), pin);
    }

    private void cancelLike(Long pin, Long actor) {
        pinCommands.deletePinLike(members.findById(actor).orElseThrow(), pin);
    }

    private int outboxCount(Long recipient, String status) {
        return jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE recipient_id = ? AND status = ? AND type <> 'NIGHT_DIGEST'",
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
