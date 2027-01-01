package com.example.plimap.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository.Attempt;
import com.example.plimap.domain.notification.service.command.FcmSendService;
import com.example.plimap.domain.notification.service.command.FcmSessionCommandService;
import com.example.plimap.domain.notification.service.command.NotificationPushWorker;
import com.example.plimap.domain.notification.service.command.NotificationPushAdmissionCommandService;
import com.example.plimap.domain.notification.sse.NotificationEmitterRegistry;
import com.example.plimap.domain.notification.sse.NotificationHeartbeatScheduler;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.task.ThreadPoolTaskSchedulerBuilder;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class FcmWorkerSchedulingConfigTest {

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner().withUserConfiguration(Fixture.class)
                .withPropertyValues("plimap.fcm.worker-delay-ms=100000");
    }

    @ParameterizedTest
    @CsvSource({"false,false", "false,true", "true,false", "true,true"})
    void 두_플래그가_켜져야_워커와_전용_스케줄러를_생성한다(boolean fcm, boolean worker) {
        runner().withPropertyValues("plimap.fcm.enabled=" + fcm, "plimap.fcm.worker-enabled=" + worker)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBeansOfType(NotificationPushWorker.class)).hasSize(fcm && worker ? 1 : 0);
                    assertThat(context.containsBean("fcmWorkerTaskScheduler")).isEqualTo(fcm && worker);
                });
    }

    @Test
    void 지연된_FCM_호출과_동시에_공통_스케줄러의_heartbeat가_실행된다() {
        CountDownLatch sending = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch heartbeat = new CountDownLatch(1);
        var sender = mock(FcmSendService.class);
        when(sender.send(any(), any(), any(), any())).thenAnswer(call -> {
            sending.countDown();
            assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
            return "accepted";
        });
        var rows = mock(NotificationPushDeliveryRepository.class);
        when(rows.claim(any())).thenReturn(Optional.of(1L));
        when(rows.lockLease(any(), any())).thenReturn(true);
        when(rows.hasSendBudget(any(), any())).thenReturn(true);
        when(rows.dueDeliveries(1L)).thenReturn(List.of(10L));
        var admissions = mock(NotificationPushAdmissionCommandService.class);
        when(admissions.route(eq(1L), any())).thenReturn(true);
        when(admissions.prepare(eq(1L), eq(10L), any())).thenReturn(new Attempt("mock-only", UUID.randomUUID(),
                UUID.randomUUID(), 1, "FOLLOW", null, 2L, 3L, 1L).withContent(
                new NotificationPushDeliveryRepository.PushContent("FOLLOW", null, 2L, 3L, "테스트", 0, null, null, null),
                Instant.now()));
        var registry = mock(NotificationEmitterRegistry.class);
        doAnswer(call -> { heartbeat.countDown(); return null; }).when(registry).sendHeartbeatToAll();

        runner().withBean(FcmSendService.class, () -> sender)
                .withBean(NotificationPushDeliveryRepository.class, () -> rows)
                .withBean(NotificationPushAdmissionCommandService.class, () -> admissions)
                .withPropertyValues("plimap.fcm.enabled=true", "plimap.fcm.worker-enabled=true")
                .run(context -> {
                    try {
                        assertThat(sending.await(5, TimeUnit.SECONDS)).isTrue();
                        ThreadPoolTaskScheduler common = context.getBean("taskScheduler", ThreadPoolTaskScheduler.class);
                        ThreadPoolTaskScheduler dedicated = context.getBean("fcmWorkerTaskScheduler", ThreadPoolTaskScheduler.class);
                        assertThat(common).isNotSameAs(dedicated);
                        common.schedule(new NotificationHeartbeatScheduler(registry)::sendHeartbeat, Instant.now());
                        assertThat(heartbeat.await(3, TimeUnit.SECONDS)).isTrue();
                        verify(registry).sendHeartbeatToAll();
                    } finally {
                        release.countDown();
                    }
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @Import({FcmWorkerSchedulingConfig.class, NotificationPushWorker.class})
    static class Fixture {
        @Bean
        ThreadPoolTaskSchedulerBuilder builder() {
            return new ThreadPoolTaskSchedulerBuilder();
        }

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        FcmSessionCommandService sessions() {
            return mock(FcmSessionCommandService.class);
        }

        @Bean
        TransactionTemplate transactions() {
            TransactionTemplate template = mock(TransactionTemplate.class);
            when(template.execute(any())).thenAnswer(call -> {
                TransactionCallback<?> callback = call.getArgument(0);
                return callback.doInTransaction(mock(TransactionStatus.class));
            });
            return template;
        }

        @Bean
        @org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
        NotificationPushAdmissionCommandService admissions() {
            return mock(NotificationPushAdmissionCommandService.class);
        }

        @Bean
        @org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
        FcmSendService sender() {
            return mock(FcmSendService.class);
        }

        @Bean
        @org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
        NotificationPushDeliveryRepository repository() {
            return mock(NotificationPushDeliveryRepository.class);
        }
    }
}
