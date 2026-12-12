package com.example.plimap.domain.notification.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberWithdrawalCommandService;
import com.example.plimap.domain.notification.exception.FcmSessionErrorCode;
import com.example.plimap.domain.notification.exception.NotificationException;
import com.example.plimap.domain.notification.service.command.FcmSessionCommandService;
import com.example.plimap.support.PostgisContainerConfiguration;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class DeviceTokenRepositoryTest {

    @Autowired private DeviceTokenRepository tokens;
    @Autowired private MemberRepository members;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate transactions;
    @Autowired private FcmSessionCommandService sessions;
    @Autowired private FcmSessionRepository sessionRows;
    @Autowired private MemberWithdrawalCommandService withdrawals;

    @Test
    void 갱신이_먼저_커밋하면_로그아웃이_최신_토큰을_삭제한다() throws Exception {
        assertLogoutRace(true);
    }

    @Test
    void 로그아웃이_먼저_커밋하면_대기하던_등록을_거부한다() throws Exception {
        assertLogoutRace(false);
    }

    @Test
    void 같은_토큰을_다시_등록하면_이전_발송_결과는_삭제할_수_없다() {
        Long memberId = createMember("재등록");
        UUID sessionId = sessions.create(memberId, Duration.ofDays(14));
        sessions.register(memberId, sessionId, "repeat-token");
        UUID oldVersion = registrationVersion(sessionId);

        sessions.register(memberId, sessionId, "repeat-token");

        UUID currentVersion = registrationVersion(sessionId);
        assertThat(currentVersion).isNotEqualTo(oldVersion);
        assertThat(sessions.deleteUnregistered(sessionId, "repeat-token", oldVersion)).isFalse();
        assertThat(tokens.isCurrentEligibleRegistration(memberId, sessionId, "repeat-token", currentVersion)).isTrue();
        assertThat(sessions.deleteUnregistered(sessionId, "repeat-token", currentVersion)).isTrue();
    }

    @Test
    void 정리_배치를_기다리지_않고_만료_세션의_토큰을_다시_등록한다() {
        Long first = createMember("만료전회원");
        Long second = createMember("만료후회원");
        UUID expired = sessions.create(first, Duration.ofDays(14));
        UUID current = sessions.create(second, Duration.ofDays(14));
        String token = "expired-recovery-token";
        sessions.register(first, expired, token);
        UUID oldVersion = registrationVersion(expired);
        jdbc.update("UPDATE fcm_session SET expires_at = CURRENT_TIMESTAMP - interval '1 second' WHERE id = ?", expired);

        sessions.register(second, current, token);

        assertThat(sessions.deleteUnregistered(expired, token, oldVersion)).isFalse();
        assertThat(tokens.isCurrentEligibleRegistration(second, current, token, registrationVersion(current))).isTrue();
    }

    @Test
    void 다른_FCM_세션에서_같은_토큰을_동시에_등록하면_한_세션만_소유한다() throws Exception {
        Long first = createMember("동시등록가");
        Long second = createMember("동시등록나");
        UUID firstSession = sessions.create(first, Duration.ofDays(14));
        UUID secondSession = sessions.create(second, Duration.ofDays(14));
        String token = "concurrent-fcm-token";
        var start = new CountDownLatch(1);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var firstResult = executor.submit(() -> registerConcurrently(start, first, firstSession, token));
            var secondResult = executor.submit(() -> registerConcurrently(start, second, secondSession, token));
            start.countDown();
            assertThat(firstResult.get(10, TimeUnit.SECONDS))
                    .isNotEqualTo(secondResult.get(10, TimeUnit.SECONDS));
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM device_token WHERE token = ?",
                Integer.class, token)).isEqualTo(1);
    }

    private boolean registerConcurrently(CountDownLatch start, Long memberId, UUID sessionId, String token) {
        awaitStarted(start);
        try {
            sessions.register(memberId, sessionId, token);
            return true;
        } catch (NotificationException exception) {
            assertThat(exception.getErrorCode()).isEqualTo(FcmSessionErrorCode.TOKEN_CONFLICT);
            return false;
        }
    }

    @Test
    void 다른_활성_세션의_토큰을_이전하지_않고_로그에_토큰을_남기지_않는다(CapturedOutput output) {
        Long first = createMember("활성세션가");
        Long second = createMember("활성세션나");
        UUID firstSession = sessions.create(first, Duration.ofDays(14));
        UUID secondSession = sessions.create(second, Duration.ofDays(14));
        sessions.register(first, firstSession, "session-conflict-token");
        UUID version = registrationVersion(firstSession);

        assertThatThrownBy(() -> sessions.register(second, secondSession, "session-conflict-token"))
                .isInstanceOfSatisfying(NotificationException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(FcmSessionErrorCode.TOKEN_CONFLICT));

        assertThat(tokens.isCurrentEligibleRegistration(first, firstSession, "session-conflict-token", version)).isTrue();
        assertThat(output.getAll()).doesNotContain("session-conflict-token");
    }

    @Test
    void 회원_삭제를_롤백하면_토큰을_유지하고_커밋하면_세션과_함께_삭제한다() {
        Long memberId = createMember("삭제롤백");
        UUID sessionId = sessions.create(memberId, Duration.ofDays(14));
        sessions.register(memberId, sessionId, "withdrawal-rollback-token");
        UUID version = registrationVersion(sessionId);

        transactions.executeWithoutResult(status -> {
            withdrawals.withdrawVoluntarily(memberId, null);
            status.setRollbackOnly();
        });
        assertThat(tokens.isCurrentEligibleRegistration(memberId, sessionId, "withdrawal-rollback-token", version))
                .isTrue();

        withdrawals.withdrawByPenalty(memberId);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fcm_session WHERE id = ?", Integer.class, sessionId))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM device_token WHERE fcm_session_id = ?",
                Integer.class, sessionId)).isZero();
    }

    @Test
    void 만료된_세션은_재발급_연장으로_되살리지_않고_정리시_토큰도_제거한다() {
        Long memberId = createMember("만료정리");
        UUID sessionId = sessions.create(memberId, Duration.ofDays(14));
        sessions.register(memberId, sessionId, "expired-cleanup-token");
        UUID version = registrationVersion(sessionId);
        jdbc.update("UPDATE fcm_session SET expires_at = CURRENT_TIMESTAMP - interval '1 second' WHERE id = ?", sessionId);

        assertThatThrownBy(() -> sessions.extend(memberId, sessionId, Duration.ofDays(14)))
                .isInstanceOf(NotificationException.class);
        assertThat(tokens.isCurrentEligibleRegistration(memberId, sessionId, "expired-cleanup-token", version))
                .isFalse();
        sessionRows.deleteExpired();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM device_token WHERE fcm_session_id = ?",
                Integer.class, sessionId)).isZero();
    }

    @Test
    void 계정을_전환해도_이전_세션은_토큰을_되찾지_못하고_다른_기기는_유지된다() {
        Long first = createMember("전환전회원");
        Long second = createMember("전환후회원");
        UUID oldSession = sessions.create(first, Duration.ofDays(14));
        UUID otherDevice = sessions.create(first, Duration.ofDays(14));
        UUID newSession = sessions.create(second, Duration.ofDays(14));
        sessions.register(first, oldSession, "switch-token");
        sessions.register(first, otherDevice, "other-device-token");
        UUID otherVersion = registrationVersion(otherDevice);

        sessions.revoke(first, oldSession);
        assertThatThrownBy(() -> sessions.extend(first, oldSession, Duration.ofDays(14)))
                .isInstanceOf(NotificationException.class);
        sessions.register(second, newSession, "switch-token");

        assertThatThrownBy(() -> sessions.register(first, oldSession, "switch-token"))
                .isInstanceOfSatisfying(NotificationException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(FcmSessionErrorCode.SESSION_INACTIVE));
        assertThat(tokens.isCurrentEligibleRegistration(second, newSession, "switch-token", registrationVersion(newSession)))
                .isTrue();
        assertThat(tokens.isCurrentEligibleRegistration(first, otherDevice, "other-device-token", otherVersion))
                .isTrue();
    }

    @Test
    void 정지_후에는_토큰_등록을_막고_기존_토큰_삭제는_허용한다() {
        Long memberId = createMember("정지회원");
        UUID sessionId = sessions.create(memberId, Duration.ofDays(14));
        sessions.register(memberId, sessionId, "suspended-member-token");
        UUID version = registrationVersion(sessionId);
        jdbc.update("UPDATE member SET status = 'SUSPENDED' WHERE id = ?", memberId);

        assertThatThrownBy(() -> sessions.register(memberId, sessionId, "new-suspended-token"))
                .isInstanceOf(com.example.plimap.domain.member.exception.MemberException.class);
        assertThat(tokens.isCurrentEligibleRegistration(memberId, sessionId, "suspended-member-token", version))
                .isFalse();
        sessions.delete(memberId, sessionId);
        sessions.revoke(memberId, sessionId);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM device_token WHERE fcm_session_id = ?",
                Integer.class, sessionId)).isZero();
    }

    @Test
    void 자발적_탈퇴_커밋을_기다리던_토큰_등록은_실패한다() throws Exception {
        assertRegistrationAfterWithdrawal("자진탈퇴경합", id -> withdrawals.withdrawVoluntarily(id, null));
    }

    @Test
    void 제재_탈퇴_커밋을_기다리던_토큰_등록은_실패한다() throws Exception {
        assertRegistrationAfterWithdrawal("제재탈퇴경합", withdrawals::withdrawByPenalty);
    }

    private void assertRegistrationAfterWithdrawal(String nickname, java.util.function.Consumer<Long> withdraw)
            throws Exception {
        Long memberId = createMember(nickname);
        UUID sessionId = sessions.create(memberId, Duration.ofDays(14));
        sessions.register(memberId, sessionId, "withdraw-" + sessionId);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            CountDownLatch started = new CountDownLatch(1);
            var attempt = transactions.execute(status -> {
                withdraw.accept(memberId);
                var future = executor.submit(() -> transactions.executeWithoutResult(waiting -> {
                    started.countDown();
                    assertThatThrownBy(() -> sessions.register(memberId, sessionId, "late-" + sessionId))
                            .isInstanceOf(com.example.plimap.domain.member.exception.MemberException.class);
                    waiting.setRollbackOnly();
                }));
                awaitStarted(started);
                return future;
            });
            attempt.get(10, TimeUnit.SECONDS);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM device_token WHERE member_id = ?",
                Integer.class, memberId)).isZero();
    }

    private Long createMember(String nickname) {
        return members.save(Member.builder().name("테스트").nickname(nickname).build()).getId();
    }

    private UUID registrationVersion(UUID sessionId) {
        return jdbc.queryForObject("SELECT registration_version FROM device_token WHERE fcm_session_id = ?",
                UUID.class, sessionId);
    }

    private void assertLogoutRace(boolean registerFirst) throws Exception {
        Long memberId = createMember(registerFirst ? "등록우선" : "종료우선");
        UUID sessionId = sessions.create(memberId, Duration.ofDays(14));
        String token = "race-" + sessionId;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            CountDownLatch secondStarted = new CountDownLatch(1);
            var second = transactions.execute(status -> {
                if (registerFirst) {
                    sessions.register(memberId, sessionId, token);
                } else {
                    sessions.revoke(memberId, sessionId);
                }
                var future = executor.submit(() -> transactions.executeWithoutResult(otherStatus -> {
                    secondStarted.countDown();
                    if (registerFirst) {
                        sessions.revoke(memberId, sessionId);
                    } else {
                        assertThatThrownBy(() -> sessions.register(memberId, sessionId, token))
                                .isInstanceOfSatisfying(NotificationException.class,
                                        error -> assertThat(error.getErrorCode()).isEqualTo(FcmSessionErrorCode.SESSION_INACTIVE));
                        otherStatus.setRollbackOnly();
                    }
                }));
                awaitStarted(secondStarted);
                return future;
            });
            second.get(10, TimeUnit.SECONDS);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM device_token WHERE fcm_session_id = ?",
                Integer.class, sessionId)).isZero();
    }

    private void awaitStarted(CountDownLatch started) {
        try {
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

}
