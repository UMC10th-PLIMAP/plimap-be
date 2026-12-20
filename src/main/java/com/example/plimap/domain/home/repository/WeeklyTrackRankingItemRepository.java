package com.example.plimap.domain.home.repository;

import com.example.plimap.domain.home.entity.WeeklyTrackRankingItem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface WeeklyTrackRankingItemRepository extends JpaRepository<WeeklyTrackRankingItem, Long> {

    List<WeeklyTrackRankingItem> findAllBySnapshotIdOrderByRankAsc(Long snapshotId);

    @EntityGraph(attributePaths = "track")
    List<WeeklyTrackRankingItem> findWithTrackBySnapshotIdOrderByRankAsc(Long snapshotId);

    /**
     * 같은 기준일 재집계 시 호출자가 삭제와 새 Item 저장을 하나의 트랜잭션으로 묶는다.
     * INSERT 전 DELETE를 실행하여 기존 순위/곡 UNIQUE 충돌을 방지한다.
     * 벌크 삭제 후 영속성 컨텍스트가 초기화되므로 기존 Item 참조를 재사용하지 않는다.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from WeeklyTrackRankingItem item where item.snapshot.id = :snapshotId")
    int deleteAllBySnapshotId(@Param("snapshotId") Long snapshotId);
}
