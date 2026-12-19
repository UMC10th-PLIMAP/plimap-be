package com.example.plimap.domain.place.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PlaceFirstPinRepository {

    private final JdbcClient jdbc;

    public Optional<Target> findActive(Long placeId) {
        return jdbc.sql("""
                SELECT p.id, p.member_id, p.report_count FROM place s JOIN pin p ON p.id = s.first_pin_id
                WHERE s.id = :place AND s.first_pin_state = 'ACTIVE' AND p.deleted_at IS NULL
                """).param("place", placeId).query((rs, row) ->
                new Target(rs.getLong("id"), rs.getLong("member_id"), rs.getInt("report_count"))).optional();
    }

    public void lockPlace(Long placeId) {
        jdbc.sql("SELECT id FROM place WHERE id = :place FOR NO KEY UPDATE")
                .param("place", placeId).query(Long.class).optional();
    }

    public void lockPin(Long pinId) {
        jdbc.sql("SELECT id FROM pin WHERE id = :pin FOR NO KEY UPDATE")
                .param("pin", pinId).query(Long.class).optional();
    }

    public boolean tryLockPin(Long pinId) {
        return jdbc.sql("SELECT id FROM pin WHERE id = :pin FOR NO KEY UPDATE SKIP LOCKED")
                .param("pin", pinId).query(Long.class).optional().isPresent();
    }

    public boolean register(Long placeId, Long pinId) {
        return jdbc.sql("""
                UPDATE place SET first_pin_state = 'ACTIVE', first_pin_id = :pin
                WHERE id = :place AND first_pin_state = 'UNREGISTERED'
                  AND EXISTS (SELECT 1 FROM pin WHERE id = :pin AND place_id = :place AND deleted_at IS NULL)
                """).param("place", placeId).param("pin", pinId).update() == 1;
    }

    public void disableDeleted(List<Long> pinIds) {
        if (pinIds.isEmpty()) {
            return;
        }
        jdbc.sql("""
                WITH affected AS (
                    SELECT id FROM place WHERE first_pin_id IN (:pins) ORDER BY id FOR NO KEY UPDATE
                )
                UPDATE place SET first_pin_state = 'DISABLED', first_pin_id = NULL
                WHERE id IN (SELECT id FROM affected) AND first_pin_id IN (:pins)
                """).param("pins", pinIds).update();
    }

    public boolean initializeVerifiedPin(Long placeId, Long pinId) {
        return jdbc.sql("""
                UPDATE place SET first_pin_state = 'ACTIVE', first_pin_id = :pin
                WHERE id = :place AND first_pin_state = 'LEGACY_PENDING'
                  AND EXISTS (SELECT 1 FROM pin WHERE id = :pin AND place_id = :place AND deleted_at IS NULL)
                """).param("place", placeId).param("pin", pinId).update() == 1;
    }

    public void disableUnverified(Long placeId) {
        jdbc.sql("""
                UPDATE place SET first_pin_state = 'DISABLED'
                WHERE id = :place AND first_pin_state = 'LEGACY_PENDING'
                """).param("place", placeId).update();
    }

    public long countSavers(Long placeId, Long ownerId) {
        return jdbc.sql("SELECT count(*) FROM place_bookmark WHERE place_id = :place AND member_id <> :owner")
                .param("place", placeId).param("owner", ownerId).query(Long.class).single();
    }

    public boolean recordMilestone(Long pinId, int step, UUID eventId) {
        return jdbc.sql("""
                INSERT INTO pin_save_milestone (pin_id, step, event_id) VALUES (:pin, :step, :event)
                ON CONFLICT (pin_id, step) DO NOTHING
                """).param("pin", pinId).param("step", step).param("event", eventId).update() == 1;
    }

    public void seedReachedMilestones(Long placeId, Target target) {
        long count = countSavers(placeId, target.ownerId());
        jdbc.sql("""
                INSERT INTO pin_save_milestone (pin_id, step, event_id)
                SELECT :pin, steps.step, gen_random_uuid()
                FROM (VALUES (1), (5), (10), (50), (100)) AS steps(step)
                WHERE steps.step <= :count
                ON CONFLICT (pin_id, step) DO NOTHING
                """).param("pin", target.pinId()).param("count", count).update();
    }

    public record Target(Long pinId, Long ownerId, int reportCount) {}
}
