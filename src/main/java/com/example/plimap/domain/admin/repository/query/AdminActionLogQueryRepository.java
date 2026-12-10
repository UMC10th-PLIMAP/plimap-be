package com.example.plimap.domain.admin.repository.query;

import com.example.plimap.domain.admin.entity.AdminActionLog;
import com.example.plimap.domain.admin.enums.AdminAction;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface AdminActionLogQueryRepository {

    // [from, to) 기간의 로그를 최신순으로 조회한다. adminId·action·targetMemberId는 null이면 거르지 않는다.
    Page<AdminActionLog> searchLogs(Instant from, Instant to, Long adminId, AdminAction action, Long targetMemberId,
                                    Pageable pageable);
}
