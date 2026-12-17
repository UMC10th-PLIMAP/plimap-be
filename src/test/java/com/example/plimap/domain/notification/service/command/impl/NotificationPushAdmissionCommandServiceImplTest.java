package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.notification.repository.NotificationPushAdmissionRepository;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository;
import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository.Attempt;
import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import com.example.plimap.domain.notification.service.NotificationPushAdmissionPolicy;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationPushAdmissionCommandServiceImplTest {
    @Mock private NotificationPushDeliveryRepository deliveries;
    @Mock private NotificationPushAdmissionRepository admissions;
    @Mock private MemberInteractionLock members;
    @Mock private NotificationTimeRepository time;
    @Mock private com.example.plimap.domain.notification.repository.NotificationPushNightRepository nights;
    private NotificationPushAdmissionCommandServiceImpl service;
    private final Instant now = Instant.parse("2026-12-16T03:00:00Z");
    private final LocalDate date = LocalDate.parse("2026-12-16");
    private final UUID lease = UUID.randomUUID();

    @BeforeEach
    void 준비한다() {
        service = new NotificationPushAdmissionCommandServiceImpl(deliveries, admissions, members, time,
                new NotificationPushAdmissionPolicy(), nights);
    }

    @Test
    void 회원락_이후_발송가능_기기를_확인하고_같은_DB시각으로_할당과_시도를_저장한다() {
        // given
        Attempt attempt = validAttempt("PIN_LIKED");
        // when
        assertThat(service.prepare(10L, 20L, lease)).isSameAs(attempt);
        // then
        var ordered = inOrder(members, deliveries, time, admissions);
        ordered.verify(members).lock(List.of(1L));
        ordered.verify(deliveries).lockLease(10L, lease);
        ordered.verify(time).currentTime();
        ordered.verify(deliveries).findAttempt(10L, 20L);
        ordered.verify(admissions).insert(1L, 10L, date, now);
        ordered.verify(admissions).savePinGate(1L, 30L, 10L, now.plusSeconds(3600));
        ordered.verify(deliveries).markSending(20L);
    }

    @Test
    void 같은날의_할당은_재사용하고_기기별_시도만_증가한다() {
        // given
        validAttempt("PIN_LIKED");
        when(admissions.exists(1L, 10L, date)).thenReturn(true);
        // when
        assertThat(service.prepare(10L, 20L, lease)).isNotNull();
        // then
        verify(admissions, never()).count(any(), any());
        verify(admissions, never()).insert(any(), any(), any(), any());
        verify(admissions, never()).savePinGate(any(), any(), any(), any());
        verify(deliveries).markSending(20L);
    }

    @Test
    void 이전날짜_할당은_새날짜_집계만_추가하고_PIN슬롯을_유지한다() {
        // given
        validAttempt("PIN_LIKED");
        when(admissions.existsForOutbox(1L, 10L)).thenReturn(true);
        // when
        service.prepare(10L, 20L, lease);
        // then
        verify(admissions).insert(1L, 10L, date, now);
        verify(admissions, never()).findPinNextAllowedAt(any(), any());
        verify(admissions, never()).savePinGate(any(), any(), any(), any());
    }

    @Test
    void 한도_초과_판정은_후보를_폐기하지_않고_선점에서_제외하며_시도를_늘리지_않는다() {
        // given
        validAttempt("FOLLOW");
        when(admissions.count(1L, date)).thenReturn(10L);
        // when
        assertThat(service.prepare(10L, 20L, lease)).isNull();
        // then
        verify(deliveries).suppressAdmission(10L, lease, "DAILY_LIMIT", now);
        verify(deliveries, never()).markSending(any());
        verify(deliveries, never()).cancel(any(), any());
        verify(admissions, never()).insert(any(), any(), any(), any());
    }

    @Test
    void 유효한_기기가_없으면_이력을_조회하거나_집계하지_않는다() {
        // given
        when(deliveries.findRecipient(10L)).thenReturn(Optional.of(1L));
        when(deliveries.lockLease(10L, lease)).thenReturn(true);
        when(deliveries.isEligible(10L, now)).thenReturn(true);
        when(deliveries.hasSendBudget(10L, lease)).thenReturn(true);
        when(time.currentTime()).thenReturn(now);
        // when
        assertThat(service.prepare(10L, 20L, lease)).isNull();
        // then
        verify(deliveries).rejectUnavailable(20L);
        verifyNoInteractions(admissions);
    }

    @Test
    void 회원락_대기_이후_임대가_만료되면_할당하지_않는다() {
        // given
        when(deliveries.findRecipient(10L)).thenReturn(Optional.of(1L));
        // when
        assertThat(service.prepare(10L, 20L, lease)).isNull();
        // then
        verify(members).lock(List.of(1L));
        verifyNoInteractions(time, admissions);
        verify(deliveries, never()).markSending(any());
    }

    @Test
    void 한도조회_이후_잔여임대가_부족해져도_할당과_시도를_저장하지_않는다() {
        // given
        validAttempt("FOLLOW");
        when(deliveries.hasSendBudget(10L, lease)).thenReturn(true, false);
        // when
        assertThat(service.prepare(10L, 20L, lease)).isNull();
        // then
        verify(admissions, never()).insert(any(), any(), any(), any());
        verify(deliveries, never()).markSending(any());
    }

    private Attempt validAttempt(String type) {
        when(deliveries.findRecipient(10L)).thenReturn(Optional.of(1L));
        when(deliveries.lockLease(10L, lease)).thenReturn(true);
        when(deliveries.isEligible(10L, now)).thenReturn(true);
        when(deliveries.hasSendBudget(10L, lease)).thenReturn(true);
        when(time.currentTime()).thenReturn(now);
        Attempt attempt = new Attempt("mock-only", UUID.randomUUID(), UUID.randomUUID(), 1, type,
                type.equals("PIN_LIKED") ? 30L : null, 2L, 3L, 10L);
        when(deliveries.findAttempt(10L, 20L)).thenReturn(Optional.of(attempt));
        return attempt;
    }
}
