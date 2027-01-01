package com.example.plimap.domain.notification.repository;

// 곡별 집계와 발송 직전 판정에 같은 반응자 표시 조건을 사용한다.
final class TodaySongReactionSummarySql {
    static final String LATEST_REACTOR = " ORDER BY r.created_at DESC, r.member_id DESC LIMIT 1";

    private TodaySongReactionSummarySql() {}

    static String visibleReactions(String songId, String ownerId) {
        return """
                SELECT r.member_id, r.reaction_emoji_id, m.nickname, count(*) OVER () AS actor_count
                FROM today_song_reaction r JOIN member m ON m.id = r.member_id
                WHERE r.today_song_id = %s AND m.status = 'ACTIVE' AND m.deleted_at IS NULL
                  AND m.report_count < :threshold
                  AND NOT EXISTS (SELECT 1 FROM member_block b WHERE (b.blocker_id, b.blocked_id)
                      IN ((%s, r.member_id), (r.member_id, %s)))
                """.formatted(songId, ownerId, ownerId);
    }
}
