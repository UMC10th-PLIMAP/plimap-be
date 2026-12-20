package com.example.plimap.domain.auth.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.plimap.domain.auth.dto.KakaoDTO;
import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.auth.entity.SocialAccount;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.repository.SocialAccountRepository;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.member.event.MemberSuspensionStartedEvent;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest;
import com.example.plimap.domain.notification.enums.NotificationChannelPolicy;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository;
import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import com.example.plimap.domain.notification.service.NotificationPushNightPolicy;
import com.example.plimap.domain.notification.service.command.FcmSendService;
import com.example.plimap.domain.notification.service.command.FcmSessionCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushAdmissionCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushOutboxService;
import com.example.plimap.domain.notification.service.command.NotificationPushWorker;
import com.example.plimap.domain.notification.service.command.NotificationSettingsCommandService;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.global.external.fcm.FcmHttpClient;
import com.example.plimap.global.security.MemberStatusInterceptor;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {
    "plimap.fcm.enabled=true", "plimap.fcm.outbox-enabled=true", "plimap.fcm.worker-enabled=false",
    "plimap.notification.suspension-push-enabled=true", "plimap.notification.suspension-lift-enabled=true"
})
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
class SuspensionNotificationIntegrationTest {
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @Autowired private MemberRepository members;
    @Autowired private MemberCommandService commands;
    @Autowired private SocialAccountRepository socialAccounts;
    @Autowired private CustomOAuthService oauth;
    @Autowired private NotificationSettingsCommandService settings;
    @Autowired private NotificationPushOutboxService outbox;
    @Autowired private FcmSessionCommandService sessions;
    @Autowired private NotificationPushDeliveryRepository deliveries;
    @Autowired private NotificationPushAdmissionCommandService admissions;
    @Autowired private TransactionTemplate transactions;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ApplicationEventPublisher events;
    @MockitoSpyBean private NotificationTimeRepository time;
    @MockitoBean private FirebaseApp firebaseApp;
    @MockitoBean private FirebaseMessaging firebaseMessaging;
    @MockitoBean private FcmHttpClient httpClient;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void 필수푸시는_설정과_일일한도를_우회하고_야간에는_개별보류한다(boolean night) {
        jdbc.update("UPDATE notification_push_outbox SET status = 'CANCELLED' WHERE status = 'PENDING'");
        Long member = member().getId();
        UUID session = sessions.create(member, Duration.ofDays(2));
        sessions.register(member, session, "mock-suspension-" + UUID.randomUUID());
        settings.updateSettings(member, new NotificationSettingsRequest(false, false, false));
        Instant occurredAt = Instant.now().atZone(KST).toLocalDate()
                .atTime(night ? 22 : 12, 0).atZone(KST).toInstant();
        doReturn(occurredAt).when(time).currentTime();
        commands.applySanction(member, SuspensionPeriod.FIVE_DAYS, ReportCategory.OTHER, "비공개 사유");
        commands.applySanction(member, SuspensionPeriod.FIVE_DAYS, ReportCategory.OTHER, "추가 제재");
        UUID episodeId = jdbc.queryForObject("SELECT episode_id FROM notification_suspension_episode WHERE member_id = ?",
                UUID.class, member);
        transactions.executeWithoutResult(status -> events.publishEvent(new MemberSuspensionStartedEvent(member, episodeId)));
        assertThat(notificationTypes(member)).isEmpty();
        assertThat(outboxTypes(member)).containsExactly("SUSPENSION");
        Long candidate = jdbc.queryForObject("SELECT id FROM notification_push_outbox WHERE recipient_id = ?", Long.class, member);

        var sender = mock(FcmSendService.class);
        var worker = new NotificationPushWorker(deliveries, sender, sessions, transactions, admissions);
        Instant dispatchAt = occurredAt;
        if (night) {
            dispatchAt = NotificationPushNightPolicy.releaseAt(occurredAt).orElseThrow();
            assertThat(jdbc.queryForObject("""
                    SELECT digest_parent_id IS NULL AND available_at = ?::timestamptz
                        AND expires_at = ?::timestamptz FROM notification_push_outbox WHERE id = ?
                    """, Boolean.class, dispatchAt.toString(),
                    NotificationPushNightPolicy.deadline(dispatchAt, true).toString(), candidate)).isTrue();
            worker.poll();
            verifyNoInteractions(sender);
            doReturn(dispatchAt).when(time).currentTime();
        }
        jdbc.update("""
                INSERT INTO notification_push_admission (member_id, quota_date, outbox_id, admitted_at)
                SELECT ?, ?::date, -step, clock_timestamp() FROM generate_series(1, 10) AS steps(step)
                """, member, dispatchAt.atZone(KST).toLocalDate().toString());
        jdbc.update("UPDATE notification_push_outbox SET available_at = clock_timestamp() - interval '1 second' WHERE id = ?", candidate);
        worker.poll();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Map<String, String>> data = ArgumentCaptor.forClass(java.util.Map.class);
        verify(sender).send(anyString(), eq("PLIMAP"), eq("계정 이용 제한 안내가 도착했어요."), data.capture());
        assertThat(data.getValue()).containsExactlyInAnyOrderEntriesOf(java.util.Map.of(
                "schemaVersion", "1", "type", "SUSPENSION", "landing", "APP_HOME",
                "sentAt", dispatchAt.toString(), "pushId", candidate.toString()));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_admission WHERE member_id = ?",
                Long.class, member)).isEqualTo(10);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void 로그인과_인터셉터_해제에서_한번만_인앱_알림을_만든다(boolean login) {
        Long memberId = member().getId();
        String subject = UUID.randomUUID().toString();
        if (login) {
            socialAccounts.saveAndFlush(SocialAccount.create(members.findById(memberId).orElseThrow(),
                    AuthProvider.KAKAO, subject, "suspension-qa@example.com"));
        }
        commands.applyPenalty(memberId, ReportCategory.OTHER, "제재 테스트");
        jdbc.update("UPDATE member SET suspended_until = clock_timestamp() - interval '1 minute' WHERE id = ?", memberId);
        if (login) {
            assertThat(oauth.resolveMember(AuthProvider.KAKAO, new KakaoDTO(subject, "suspension-qa@example.com", "테스트"))
                    .getStatus()).isEqualTo(MemberStatus.ACTIVE);
        } else {
            Member suspended = members.findById(memberId).orElseThrow();
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    new AuthMember(suspended), null, List.of()));
            try {
                assertThat(new MemberStatusInterceptor(commands).preHandle(new MockHttpServletRequest("GET", "/api/v1/pins/1"),
                        new MockHttpServletResponse(), new Object())).isTrue();
            } finally {
                SecurityContextHolder.clearContext();
            }
        }
        assertThat(commands.liftSuspension(memberId).getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(notificationTypes(memberId)).containsExactly("SUSPENSION_LIFTED");
        assertThat(outboxTypes(memberId)).containsExactly("SUSPENSION");
        Long oldCandidate = jdbc.queryForObject("SELECT id FROM notification_push_outbox WHERE recipient_id = ?",
                Long.class, memberId);
        UUID oldEpisode = jdbc.queryForObject("SELECT event_id FROM notification_push_outbox WHERE id = ?", UUID.class, oldCandidate);
        transactions.executeWithoutResult(status -> events.publishEvent(new MemberSuspensionStartedEvent(memberId, oldEpisode)));
        assertThat(outboxTypes(memberId)).containsExactly("SUSPENSION");
        assertThat(deliveries.isEligible(oldCandidate, Instant.now())).isFalse();
        commands.applySanction(memberId, SuspensionPeriod.ONE_DAY, ReportCategory.OTHER, "새 이용 제한");
        assertThat(deliveries.isEligible(oldCandidate, Instant.now())).isFalse();
        assertThat(outboxTypes(memberId)).containsExactly("SUSPENSION", "SUSPENSION");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void 인증_요청_없이_만료된_제재에_다시_제재하면_새_회차가_생긴다(boolean penalty) {
        Long memberId = member().getId();
        commands.applySanction(memberId, SuspensionPeriod.ONE_DAY, ReportCategory.OTHER, "첫 제재");
        commands.applySanction(memberId, SuspensionPeriod.ONE_DAY, ReportCategory.OTHER, "정지 중 추가 제재");
        assertThat(outboxTypes(memberId)).containsExactly("SUSPENSION");
        Long oldCandidate = jdbc.queryForObject("SELECT id FROM notification_push_outbox WHERE recipient_id = ?",
                Long.class, memberId);
        UUID oldEpisode = jdbc.queryForObject("SELECT event_id FROM notification_push_outbox WHERE id = ?", UUID.class, oldCandidate);
        jdbc.update("UPDATE member SET suspended_until = clock_timestamp() WHERE id = ?", memberId);

        boolean withdraw = penalty
                ? commands.applyPenalty(memberId, ReportCategory.OTHER, "만료 후 벌점")
                : commands.applySanction(memberId, SuspensionPeriod.ONE_DAY, ReportCategory.OTHER, "만료 후 제재");

        assertThat(withdraw).isFalse();
        assertThat(outboxTypes(memberId)).containsExactly("SUSPENSION", "SUSPENSION");
        assertThat(deliveries.isEligible(oldCandidate, Instant.now())).isFalse();
        assertThat(jdbc.queryForObject("SELECT lifted_at IS NOT NULL FROM notification_suspension_episode WHERE episode_id = ?",
                Boolean.class, oldEpisode)).isTrue();
        assertThat(notificationTypes(memberId)).isEmpty();
        Long newCandidate = jdbc.queryForObject("SELECT max(id) FROM notification_push_outbox WHERE recipient_id = ?",
                Long.class, memberId);
        UUID newEpisode = jdbc.queryForObject("SELECT event_id FROM notification_push_outbox WHERE id = ?", UUID.class, newCandidate);
        transactions.executeWithoutResult(status -> events.publishEvent(new MemberSuspensionStartedEvent(memberId, newEpisode, true)));
        assertThat(outboxTypes(memberId)).containsExactly("SUSPENSION", "SUSPENSION");
        assertThat(deliveries.isEligible(newCandidate, Instant.now())).isTrue();
    }

    @Test
    void 자동탈퇴_대상과_기존_만료제재는_소급해서_알리지_않는다() {
        Long automatic = member().getId();
        assertThat(commands.applySanction(automatic, SuspensionPeriod.PERMANENT, ReportCategory.OTHER, "자동 탈퇴")).isTrue();
        assertThat(outboxTypes(automatic)).isEmpty();
        assertThat(notificationTypes(automatic)).isEmpty();

        Long legacy = member().getId();
        jdbc.update("UPDATE member SET status = 'SUSPENDED', suspended_until = clock_timestamp() - interval '1 minute' WHERE id = ?",
                legacy);
        assertThat(commands.liftSuspension(legacy).getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(notificationTypes(legacy)).isEmpty();
    }

    @Test
    void 일반푸시의_정지회원_자격과_등록버전_검증은_유지된다() {
        Long member = member().getId();
        UUID session = sessions.create(member, Duration.ofDays(2));
        sessions.register(member, session, "mock-version-" + UUID.randomUUID());
        commands.applyPenalty(member, ReportCategory.OTHER, "정지");
        Long mandatory = jdbc.queryForObject("SELECT id FROM notification_push_outbox WHERE recipient_id = ?",
                Long.class, member);
        String key = UUID.randomUUID().toString();
        transactions.executeWithoutResult(status -> outbox.enqueue(key, UUID.randomUUID(),
                NotificationChannelPolicy.FOLLOW, member, member, null, Instant.now()));
        Long ordinary = jdbc.queryForObject("SELECT id FROM notification_push_outbox WHERE deduplication_key = ?", Long.class, key);
        assertThat(deliveries.isEligible(ordinary, Instant.now())).isFalse();
        assertThat(deliveries.isEligible(mandatory, Instant.now())).isTrue();
        transactions.executeWithoutResult(status -> deliveries.createDeliveries(mandatory));
        Long delivery = deliveries.dueDeliveries(mandatory).getFirst();
        jdbc.update("UPDATE device_token SET registration_version = ? WHERE fcm_session_id = ?", UUID.randomUUID(), session);
        assertThat(deliveries.findAttempt(mandatory, delivery)).isEmpty();
    }

    private Member member() {
        return members.saveAndFlush(Member.builder().nickname(UUID.randomUUID().toString().substring(0, 8)).build());
    }

    private List<String> notificationTypes(Long member) {
        return jdbc.queryForList("SELECT type FROM notification WHERE recipient_id = ? ORDER BY id", String.class, member);
    }

    private List<String> outboxTypes(Long member) {
        return jdbc.queryForList("SELECT type FROM notification_push_outbox WHERE recipient_id = ? ORDER BY id", String.class, member);
    }
}
