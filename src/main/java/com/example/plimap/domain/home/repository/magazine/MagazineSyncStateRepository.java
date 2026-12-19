package com.example.plimap.domain.home.repository.magazine;

import com.example.plimap.domain.home.entity.MagazineSyncState;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface MagazineSyncStateRepository extends JpaRepository<MagazineSyncState, Short> {

    // 여러 인스턴스의 스케줄러와 수동 동기화가 동시에 게시물을 고치지 않도록 상태 행을 잠근다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM MagazineSyncState s WHERE s.id = :id")
    Optional<MagazineSyncState> findForUpdate(@Param("id") Short id);

    // nextval은 읽기 전용 트랜잭션에서 쓸 수 없어 쓰기 트랜잭션으로 연다.
    @Transactional
    @Query(value = "SELECT nextval('magazine_sync_generation_seq')", nativeQuery = true)
    long nextGeneration();
}
