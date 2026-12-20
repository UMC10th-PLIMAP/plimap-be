package com.example.plimap.domain.admin.repository;

import com.example.plimap.domain.admin.entity.PenaltyHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PenaltyHistoryRepository extends JpaRepository<PenaltyHistory, Long> {

    // 벌점은 초기화되지 않으므로 전체 이력을 최신순으로 준다(ADM-05 화면 5).
    List<PenaltyHistory> findByMemberIdOrderByCreatedAtDescIdDesc(Long memberId);
}
