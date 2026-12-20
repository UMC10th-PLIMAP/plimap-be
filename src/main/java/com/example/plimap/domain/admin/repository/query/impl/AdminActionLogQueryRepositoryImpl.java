package com.example.plimap.domain.admin.repository.query.impl;

import com.example.plimap.domain.admin.entity.AdminActionLog;
import com.example.plimap.domain.admin.entity.QAdminActionLog;
import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.admin.repository.query.AdminActionLogQueryRepository;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AdminActionLogQueryRepositoryImpl implements AdminActionLogQueryRepository {

    private static final QAdminActionLog log = QAdminActionLog.adminActionLog;

    private final JPAQueryFactory queryFactory;

    @Override
    public Page<AdminActionLog> searchLogs(Instant from, Instant to, Long adminId, AdminAction action,
                                           Long targetMemberId, Pageable pageable) {
        BooleanExpression[] conditions = {
                log.createdAt.goe(from),
                log.createdAt.lt(to),
                adminId == null ? null : log.adminId.eq(adminId),
                action == null ? null : log.action.eq(action),
                targetMemberId == null ? null : log.targetMemberId.eq(targetMemberId)
        };

        List<AdminActionLog> content = queryFactory
                .selectFrom(log)
                .where(conditions)
                .orderBy(log.createdAt.desc(), log.id.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();
        Long total = queryFactory
                .select(log.count())
                .from(log)
                .where(conditions)
                .fetchOne();
        return new PageImpl<>(content, pageable, total == null ? 0 : total);
    }
}
