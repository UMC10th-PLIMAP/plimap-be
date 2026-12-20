package com.example.plimap.domain.home.repository.lock;

import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class WeeklyTrackRankingLockRepository {

    private final EntityManager entityManager;

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean tryAcquire(LocalDate baseDate) {
        // 대기하지 않음
        // REPEATABLE READ에서 잠금 대기 전 만들어진 오래된 조회 스냅샷 재사용해 다른 실행의 성공 결과를 덮어쓰지 않도록 중복 실행은 실패 처리함
        return (Boolean) entityManager.createNativeQuery(
                        "SELECT pg_try_advisory_xact_lock(hashtextextended(:lockKey, 0))")
                .setParameter("lockKey", "WEEKLY_TRACK_RANKING|" + baseDate)
                .getSingleResult();
    }
}
