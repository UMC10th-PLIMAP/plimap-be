package com.example.plimap.domain.home.repository.magazine;

import com.example.plimap.domain.home.entity.MagazineSyncState;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MagazineSyncStateRepository extends JpaRepository<MagazineSyncState, Short> {

    // 여러 인스턴스의 스케줄러와 수동 동기화가 동시에 게시물을 고치지 않도록 상태 행을 잠근다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM MagazineSyncState s WHERE s.id = :id")
    Optional<MagazineSyncState> findForUpdate(@Param("id") Short id);
}
