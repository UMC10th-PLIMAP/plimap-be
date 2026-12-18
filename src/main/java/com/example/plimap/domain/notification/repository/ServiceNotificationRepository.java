package com.example.plimap.domain.notification.repository;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ServiceNotificationRepository {
    private final JdbcClient jdbc;

    public boolean enroll(Long memberId) {
        return jdbc.sql("""
                INSERT INTO notification_onboarding (member_id, reminder_due_at)
                VALUES (:member, clock_timestamp() + interval '24 hours')
                ON CONFLICT DO NOTHING
                """).param("member", memberId).update() == 1;
    }

    public void recordFirstPin(Long memberId) {
        jdbc.sql("INSERT INTO notification_first_pin (member_id) VALUES (:member) ON CONFLICT DO NOTHING")
                .param("member", memberId).update();
    }

    public List<Long> findDueReminders() {
        return jdbc.sql("""
                SELECT member_id FROM notification_onboarding
                WHERE reminder_processed_at IS NULL AND reminder_due_at <= clock_timestamp()
                ORDER BY reminder_due_at, member_id LIMIT 100
                """).query(Long.class).list();
    }

    public boolean consumeReminder(Long memberId) {
        return jdbc.sql("""
                UPDATE notification_onboarding SET reminder_processed_at = clock_timestamp()
                WHERE member_id = :member AND reminder_processed_at IS NULL AND reminder_due_at <= clock_timestamp()
                """).param("member", memberId).update() == 1;
    }

    public boolean hasRegisteredPin(Long memberId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM notification_first_pin WHERE member_id = :member)
                    OR EXISTS (SELECT 1 FROM pin WHERE member_id = :member)
                """).param("member", memberId).query(Boolean.class).single();
    }

    public List<ResolvedReport> findPendingReports() {
        return jdbc.sql("""
                SELECT report_id, reporter_id FROM notification_report_resolution
                WHERE reporter_id IS NOT NULL ORDER BY report_id LIMIT 100
                """).query((rs, row) -> new ResolvedReport(rs.getLong(1), rs.getLong(2))).list();
    }

    public boolean consumeReport(ResolvedReport report) {
        return jdbc.sql("""
                UPDATE notification_report_resolution SET reporter_id = NULL
                WHERE report_id = :report AND reporter_id = :reporter
                """).param("report", report.reportId()).param("reporter", report.reporterId()).update() == 1;
    }

    public record ResolvedReport(Long reportId, Long reporterId) {}
}
