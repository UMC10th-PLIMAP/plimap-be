package com.example.plimap.domain.todaysong.repository.query.impl;

import com.example.plimap.domain.member.entity.QMember;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.todaysong.dto.ReactionCursor;
import com.example.plimap.domain.todaysong.entity.QTodaySongReaction;
import com.example.plimap.domain.todaysong.entity.TodaySongReaction;
import com.example.plimap.domain.todaysong.repository.query.TodaySongReactionQueryRepository;
import com.example.plimap.global.visibility.Visibility;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TodaySongReactionQueryRepositoryImpl implements TodaySongReactionQueryRepository {

    private final JPAQueryFactory queryFactory;
    private final QTodaySongReaction reaction = QTodaySongReaction.todaySongReaction;
    private final QMember reactor = new QMember("reactor");

    @Override
    public long countVisible(Long todaySongId, Long ownerId) {
        return queryFactory.select(reaction.createdAt.count()).from(reaction)
                .join(reaction.member, reactor)
                .where(visible(todaySongId, ownerId))
                .fetchOne();
    }

    @Override
    public List<TodaySongReaction> findVisible(Long todaySongId, Long ownerId, ReactionCursor cursor, int limit) {
        JPAQuery<TodaySongReaction> query = visibleReactions(todaySongId, ownerId);
        if (cursor != null) {
            query.where(reaction.createdAt.gt(cursor.createdAt())
                    .or(reaction.createdAt.eq(cursor.createdAt()).and(reactor.id.gt(cursor.memberId()))));
        }
        return query.orderBy(reaction.createdAt.asc(), reactor.id.asc()).limit(limit).fetch();
    }

    @Override
    public List<TodaySongReaction> findRecent(Long todaySongId, Long ownerId, int limit) {
        return visibleReactions(todaySongId, ownerId)
                .orderBy(reaction.createdAt.desc(), reactor.id.desc()).limit(limit).fetch();
    }

    private JPAQuery<TodaySongReaction> visibleReactions(Long todaySongId, Long ownerId) {
        return queryFactory.selectFrom(reaction)
                .join(reaction.member, reactor).fetchJoin()
                .where(visible(todaySongId, ownerId));
    }

    private BooleanExpression visible(Long todaySongId, Long ownerId) {
        return reaction.todaySong.id.eq(todaySongId)
                .and(reactor.status.eq(MemberStatus.ACTIVE))
                .and(reactor.deletedAt.isNull())
                .and(Visibility.memberVisibleTo(reactor, ownerId));
    }
}
