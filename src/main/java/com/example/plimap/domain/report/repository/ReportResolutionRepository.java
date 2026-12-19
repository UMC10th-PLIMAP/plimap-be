package com.example.plimap.domain.report.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ReportResolutionRepository {
    private final JdbcClient jdbc;

    public void resolvePinReports(Long pinId) {
        resolve("reported_pin_id", pinId);
    }

    public void resolveMemberReports(Long memberId) {
        resolve("reported_member_id", memberId);
    }

    private void resolve(String targetColumn, Long targetId) {
        jdbc.sql("""
                WITH resolved AS (
                    UPDATE report SET reviewed = true WHERE %s = :target AND NOT reviewed
                    RETURNING id, reporter_member_id
                )
                INSERT INTO notification_report_resolution (report_id, reporter_id)
                SELECT id, reporter_member_id FROM resolved
                ON CONFLICT (report_id) DO NOTHING
                """.formatted(targetColumn)).param("target", targetId).update();
    }
}
