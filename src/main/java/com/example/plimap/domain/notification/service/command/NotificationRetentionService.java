package com.example.plimap.domain.notification.service.command;

import com.example.plimap.domain.notification.repository.NotificationTimeRepository;
import com.example.plimap.domain.notification.repository.NotificationRetentionRepository;
import com.example.plimap.domain.notification.service.NotificationRetentionPolicy;
import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import java.time.Instant;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationRetentionService {
    private final NotificationRetentionRepository repository;
    private final NotificationTimeRepository timeRepository;
    private final MemberInteractionLock memberInteractionLock;

    @Transactional
    public int deleteExpiredBatch() {
        Instant cutoff = NotificationRetentionPolicy.cutoff(timeRepository.currentTime());
        var expired = repository.findExpiredBatch(cutoff);
        if (expired.isEmpty()) {
            return 0;
        }
        // 언팔로우/차단의 이력 갱신 및 알림 변경과 같은 회원 -> 알림 잠금 순서를 유지한다.
        memberInteractionLock.lock(expired.stream()
                .flatMap(row -> Stream.of(row.recipientId(), row.actorId())).filter(Objects::nonNull).toList());
        return repository.deleteExpiredBatch(cutoff, expired.stream().map(row -> row.id()).toList());
    }
}
