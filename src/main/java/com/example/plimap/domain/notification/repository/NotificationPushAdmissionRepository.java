package com.example.plimap.domain.notification.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationPushAdmissionRepository {
    private final JdbcClient jdbc;

    public boolean exists(Long memberId, Long outboxId, LocalDate date) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM notification_push_admission
                    WHERE member_id = :member AND outbox_id = :outbox AND quota_date = :date)
                """).param("member", memberId).param("outbox", outboxId).param("date", date)
                .query(Boolean.class).single();
    }

    public boolean existsForOutbox(Long memberId, Long outboxId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM notification_push_admission
                    WHERE member_id = :member AND outbox_id = :outbox)
                """).param("member", memberId).param("outbox", outboxId).query(Boolean.class).single();
    }

    public long count(Long memberId, LocalDate date) {
        return jdbc.sql("SELECT count(*) FROM notification_push_admission WHERE member_id = :member AND quota_date = :date")
                .param("member", memberId).param("date", date).query(Long.class).single();
    }

    public Optional<Instant> findPinNextAllowedAt(Long memberId, Long pinId) {
        return jdbc.sql("SELECT next_allowed_at FROM notification_push_pin_gate WHERE member_id = :member AND pin_id = :pin")
                .param("member", memberId).param("pin", pinId).query(OffsetDateTime.class).optional()
                .map(OffsetDateTime::toInstant);
    }

    // 호출자는 회원 행 락을 보유해야 한다. 동일 회원의 한도 검사와 삽입을 직렬화한다.
    public void insert(Long memberId, Long outboxId, LocalDate date, Instant now) {
        jdbc.sql("""
                INSERT INTO notification_push_admission (member_id, quota_date, outbox_id, admitted_at)
                VALUES (:member, :date, :outbox, :now)
                """).param("member", memberId).param("date", date).param("outbox", outboxId)
                .param("now", now.atOffset(ZoneOffset.UTC)).update();
    }

    public void savePinGate(Long memberId, Long pinId, Long outboxId, Instant nextAllowedAt) {
        jdbc.sql("""
                INSERT INTO notification_push_pin_gate (member_id, pin_id, next_allowed_at, last_outbox_id)
                VALUES (:member, :pin, :next, :outbox)
                ON CONFLICT (member_id, pin_id) DO UPDATE
                    SET next_allowed_at = EXCLUDED.next_allowed_at, last_outbox_id = EXCLUDED.last_outbox_id
                """).param("member", memberId).param("pin", pinId).param("outbox", outboxId)
                .param("next", nextAllowedAt.atOffset(ZoneOffset.UTC)).update();
    }

    public List<HistoryKey> findExpiredHistory(LocalDate cutoff, Instant now) {
        return jdbc.sql("""
                SELECT member_id, quota_date, outbox_id FROM notification_push_admission a
                WHERE quota_date < :cutoff AND NOT EXISTS (
                    SELECT 1 FROM notification_push_outbox o WHERE o.id = a.outbox_id
                    AND o.status = 'PENDING' AND o.expires_at > :now)
                ORDER BY quota_date, member_id, outbox_id LIMIT 100
                """).param("cutoff", cutoff).param("now", now.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new HistoryKey(rs.getLong("member_id"), rs.getObject("quota_date", LocalDate.class),
                        rs.getLong("outbox_id"))).list();
    }

    public List<GateKey> findExpiredGates(Instant now) {
        return jdbc.sql("""
                SELECT member_id, pin_id FROM notification_push_pin_gate WHERE next_allowed_at <= :now
                ORDER BY next_allowed_at, member_id, pin_id LIMIT 100
                """).param("now", now.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new GateKey(rs.getLong("member_id"), rs.getLong("pin_id"))).list();
    }

    public void deleteHistory(HistoryKey key, LocalDate cutoff, Instant now) {
        jdbc.sql("""
                DELETE FROM notification_push_admission a
                WHERE member_id = :member AND quota_date = :date AND outbox_id = :outbox
                    AND quota_date < :cutoff AND NOT EXISTS (
                        SELECT 1 FROM notification_push_outbox o WHERE o.id = a.outbox_id
                        AND o.status = 'PENDING' AND o.expires_at > :now)
                """).param("member", key.memberId()).param("date", key.date()).param("outbox", key.outboxId())
                .param("cutoff", cutoff).param("now", now.atOffset(ZoneOffset.UTC)).update();
    }

    public void deleteGate(GateKey key, Instant now) {
        jdbc.sql("DELETE FROM notification_push_pin_gate WHERE member_id = :member AND pin_id = :pin AND next_allowed_at <= :now")
                .param("member", key.memberId()).param("pin", key.pinId())
                .param("now", now.atOffset(ZoneOffset.UTC)).update();
    }

    public record HistoryKey(Long memberId, LocalDate date, Long outboxId) {}
    public record GateKey(Long memberId, Long pinId) {}
}
