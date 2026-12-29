package com.example.plimap.domain.todaysong.repository.query.impl;

import com.example.plimap.domain.member.entity.QMember;
import com.example.plimap.domain.member.entity.QMemberFollow;
import com.example.plimap.domain.member.entity.QMemberGenre;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.todaysong.entity.QTodaySong;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.enums.TodaySongStatus;
import com.example.plimap.domain.todaysong.repository.query.TodaySongQueryRepository;
import com.example.plimap.global.visibility.Visibility;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TodaySongQueryRepositoryImpl implements TodaySongQueryRepository {

    private final JPAQueryFactory queryFactory;
    private final QTodaySong song = QTodaySong.todaySong;
    private final QMember author = QMember.member;

    @Override
    public Optional<TodaySong> findVisibleById(Long todaySongId, Long viewerId, Instant now) {
        return Optional.ofNullable(visibleSong(todaySongId, viewerId)
                .join(song.track).fetchJoin()
                .where(song.expiresAt.gt(now))
                .fetchOne());
    }

    @Override
    public Optional<TodaySong> findReactionTargetForShare(Long todaySongId, Long viewerId) {
        // 보관·삭제와 경합할 때는 잠금을 얻은 뒤 서비스에서 만료 시각을 검사한다.
        QMember viewer = new QMember("reactingMember");
        return Optional.ofNullable(visibleSong(todaySongId, viewerId)
                .where(JPAExpressions.selectOne().from(viewer)
                        .where(viewer.id.eq(viewerId), viewer.status.eq(MemberStatus.ACTIVE),
                                viewer.deletedAt.isNull(), viewer.reportCount.lt(Visibility.REPORT_HIDE_THRESHOLD))
                        .exists())
                .setLockMode(LockModeType.PESSIMISTIC_READ)
                .fetchOne());
    }

    @Override
    public Optional<TodaySong> findViewTargetForShare(Long todaySongId, Long viewerId) {
        // 작성자는 가시성 검사에만 사용하고 보관·삭제와 경합하는 곡 행만 잠근다.
        return Optional.ofNullable(queryFactory.selectFrom(song)
                .where(song.id.eq(todaySongId), song.status.eq(TodaySongStatus.ACTIVE),
                        JPAExpressions.selectOne().from(author)
                                .where(author.id.eq(song.member.id), visibleAuthor(viewerId))
                                .exists())
                .setLockMode(LockModeType.PESSIMISTIC_READ)
                .fetchOne());
    }

    private JPAQuery<TodaySong> visibleSong(Long todaySongId, Long viewerId) {
        return queryFactory.selectFrom(song)
                .join(song.member, author).fetchJoin()
                .where(song.id.eq(todaySongId), song.status.eq(TodaySongStatus.ACTIVE), visibleAuthor(viewerId));
    }

    private BooleanExpression visibleAuthor(Long viewerId) {
        return author.status.eq(MemberStatus.ACTIVE)
                .and(author.deletedAt.isNull())
                .and(author.id.eq(viewerId).or(Visibility.memberVisibleTo(author, viewerId)));
    }

    @Override
    public List<TodaySong> findFollowingSlots(Long memberId, Instant now, int limit) {
        return activeSlots(memberId, now, List.of())
                .where(isFollowing(memberId))
                .orderBy(song.createdAt.desc(), song.id.desc())
                .limit(limit)
                .fetch();
    }

    @Override
    public List<TodaySong> findGenreRecommendedSlots(Long memberId, Instant now, List<Long> excludedMemberIds, int limit) {
        QMemberGenre targetGenre = new QMemberGenre("targetGenre");
        QMemberGenre viewerGenre = new QMemberGenre("viewerGenre");
        NumberExpression<Long> matchedGenreCount = Expressions.numberTemplate(Long.class, "({0})",
                JPAExpressions.select(targetGenre.genre.id.countDistinct()).from(targetGenre)
                        .where(targetGenre.member.id.eq(author.id), targetGenre.genre.id.in(
                                JPAExpressions.select(viewerGenre.genre.id).from(viewerGenre)
                                        .where(viewerGenre.member.id.eq(memberId))
                        ))
        );
        return activeSlots(memberId, now, excludedMemberIds)
                // 장르가 일치하지 않는 곡은 최근 등록순 단계에서 채운다.
                .where(isFollowing(memberId).not(), matchedGenreCount.gt(0L))
                .orderBy(matchedGenreCount.desc(), Expressions.numberTemplate(Double.class, "function('random')").asc())
                .limit(limit)
                .fetch();
    }

    @Override
    public List<TodaySong> findRecentSlots(Long memberId, Instant now, List<Long> excludedMemberIds, int limit) {
        return activeSlots(memberId, now, excludedMemberIds)
                .where(isFollowing(memberId).not())
                .orderBy(song.createdAt.desc(), song.id.desc())
                .limit(limit)
                .fetch();
    }

    private JPAQuery<TodaySong> activeSlots(Long memberId, Instant now, List<Long> excludedMemberIds) {
        QTodaySong newer = new QTodaySong("newerSong");
        return queryFactory.selectFrom(song)
                .join(song.member, author).fetchJoin()
                .join(song.track).fetchJoin()
                .where(
                        author.id.ne(memberId), author.status.eq(MemberStatus.ACTIVE), author.deletedAt.isNull(),
                        Visibility.memberVisibleTo(author, memberId),
                        excludedMemberIds.isEmpty() ? null : author.id.notIn(excludedMemberIds),
                        song.status.eq(TodaySongStatus.ACTIVE), song.expiresAt.gt(now),
                        JPAExpressions.selectOne().from(newer)
                                .where(
                                        newer.member.id.eq(author.id), newer.status.eq(TodaySongStatus.ACTIVE),
                                        newer.expiresAt.gt(now),
                                        newer.createdAt.gt(song.createdAt)
                                                .or(newer.createdAt.eq(song.createdAt).and(newer.id.gt(song.id)))
                                )
                                .notExists()
                );
    }

    private BooleanExpression isFollowing(Long memberId) {
        QMemberFollow follow = QMemberFollow.memberFollow;
        return JPAExpressions.selectOne().from(follow)
                .where(follow.follower.id.eq(memberId), follow.following.id.eq(author.id))
                .exists();
    }
}
