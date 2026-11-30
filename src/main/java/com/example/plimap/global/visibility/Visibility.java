package com.example.plimap.global.visibility;

import com.example.plimap.domain.member.entity.QMember;
import com.example.plimap.domain.member.entity.QMemberBlock;
import com.example.plimap.domain.pin.entity.QPin;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.jpa.JPAExpressions;

/**
 * 핀·프로필 노출 판단을 한 곳에서 한다(탈퇴 회원 · 신고 회원 정책 1-4, 4-1).
 * 핀·프로필을 반환하는 모든 조회는 개별 조건을 직접 쓰지 말고 이 클래스를 사용한다.
 *
 * <p>핀 노출 조건: 삭제되지 않음 AND 핀 신고 누적 10회 미만 AND 작성자 신고 누적 10회 미만 AND 뷰어와 작성자 사이 차단 없음(양방향)
 */
public final class Visibility {

    public static final int REPORT_HIDE_THRESHOLD = 10;

    private static final QMember AUTHOR = new QMember("visibilityAuthor");
    private static final QMemberBlock BLOCK = new QMemberBlock("visibilityBlock");

    private Visibility() {
    }

    public static BooleanExpression pinVisibleTo(QPin pin, Long viewerId) {
        BooleanExpression authorNotHidden = JPAExpressions.selectOne()
                .from(AUTHOR)
                .where(AUTHOR.id.eq(pin.member.id), AUTHOR.reportCount.goe(REPORT_HIDE_THRESHOLD))
                .notExists();
        // 작성자 본인에게는 작성자 신고 누적 숨김을 적용하지 않는다(내 피드에서 내 핀이 사라지지 않게). 본인과는 차단 관계가 없다.
        BooleanExpression authorVisible = viewerId == null ? authorNotHidden : pin.member.id.eq(viewerId).or(authorNotHidden);
        return pin.deletedAt.isNull()
                .and(pin.reportCount.lt(REPORT_HIDE_THRESHOLD))
                .and(authorVisible)
                .and(notBlocked(pin.member.id, viewerId));
    }

    public static BooleanExpression memberVisibleTo(QMember member, Long viewerId) {
        return member.reportCount.lt(REPORT_HIDE_THRESHOLD)
                .and(notBlocked(member.id, viewerId));
    }

    // viewerId가 null(비로그인)이면 차단 조건 없이 통과시킨다.
    public static BooleanExpression notBlocked(NumberPath<Long> memberId, Long viewerId) {
        if (viewerId == null) {
            return null;
        }
        return JPAExpressions.selectOne()
                .from(BLOCK)
                .where(BLOCK.id.blockerId.eq(viewerId).and(BLOCK.id.blockedId.eq(memberId))
                        .or(BLOCK.id.blockerId.eq(memberId).and(BLOCK.id.blockedId.eq(viewerId))))
                .notExists();
    }

    /**
     * 네이티브 SQL용 핀 노출 조건. pinAlias는 pin 테이블 별칭, viewerParam은 뷰어 ID 바인딩 이름(콜론 제외).
     * 앞에 AND를 붙여 WHERE 절 뒤에 이어 쓴다. viewerParam이 null(비로그인)이면 차단 조건을 뺀다.
     */
    public static String pinVisibleSql(String pinAlias, String viewerParam) {
        String base = """
                 AND %1$s.deleted_at IS NULL
                 AND %1$s.report_count < %2$d
                """.formatted(pinAlias, REPORT_HIDE_THRESHOLD);
        String authorNotHidden = """
                 NOT EXISTS (
                     SELECT 1 FROM member vis_m
                     WHERE vis_m.id = %1$s.member_id AND vis_m.report_count >= %2$d
                 )
                """.formatted(pinAlias, REPORT_HIDE_THRESHOLD);
        if (viewerParam == null) {
            return base + " AND " + authorNotHidden;
        }
        // 작성자 본인에게는 작성자 신고 누적 숨김을 적용하지 않는다(QueryDSL 버전과 동일).
        return base + " AND (%1$s.member_id = :%2$s OR ".formatted(pinAlias, viewerParam) + authorNotHidden + ")" + """
                 AND NOT EXISTS (
                     SELECT 1 FROM member_block vis_b
                     WHERE (vis_b.blocker_id = :%2$s AND vis_b.blocked_id = %1$s.member_id)
                        OR (vis_b.blocker_id = %1$s.member_id AND vis_b.blocked_id = :%2$s)
                 )
                """.formatted(pinAlias, viewerParam);
    }
}
