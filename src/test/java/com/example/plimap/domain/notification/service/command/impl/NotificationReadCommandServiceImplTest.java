package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.notification.repository.NotificationReadRepository;
import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationReadCommandServiceImplTest {
    @Mock private NotificationReadRepository repository;
    @Mock private NotificationTimeRepository timeRepository;
    @Mock private MemberInteractionLock memberInteractionLock;

    @Test
    void 회원락_이후_DB시각을_조회하고_같은_기준으로_읽음처리와_응답을_반환한다() {
        // given
        Instant dbNow = Instant.parse("2026-12-16T03:00:00Z");
        var service = new NotificationReadCommandServiceImpl(repository, timeRepository, memberInteractionLock);
        when(timeRepository.currentTime()).thenReturn(dbNow);

        // when
        Instant readThrough = service.markAllRead(1L);

        // then
        assertThat(readThrough).isEqualTo(dbNow);
        var ordered = inOrder(memberInteractionLock, timeRepository, repository);
        ordered.verify(memberInteractionLock).lock(List.of(1L));
        ordered.verify(timeRepository).currentTime();
        ordered.verify(repository).markAllRead(1L, dbNow, dbNow.minus(Duration.ofDays(30)));
    }
    @Test
    void 개별읽음도_DB시각과_동일한_만료기준을_사용한다() {
        // given
        Instant dbNow = Instant.parse("2026-12-16T03:00:00Z");
        var service = new NotificationReadCommandServiceImpl(repository, timeRepository, memberInteractionLock);
        when(timeRepository.currentTime()).thenReturn(dbNow);
        when(repository.markRead(1L, 2L, dbNow, dbNow.minus(Duration.ofDays(30)))).thenReturn(true);
        // when
        service.markRead(1L, 2L);
        // then
        org.mockito.Mockito.verify(repository).markRead(1L, 2L, dbNow, dbNow.minus(Duration.ofDays(30)));
    }
}
