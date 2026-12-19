UPDATE notification_push_outbox
SET status = 'CANCELLED', lease_id = NULL, lease_until = NULL, updated_at = clock_timestamp()
WHERE status = 'PENDING' AND admission_block_reason IS NOT NULL;

UPDATE notification_push_delivery d
SET status = 'CANCELLED', failure_reason = o.admission_block_reason, updated_at = clock_timestamp()
FROM notification_push_outbox o
WHERE d.outbox_id = o.id AND o.status = 'CANCELLED' AND o.admission_block_reason IS NOT NULL
  AND d.status IN ('PENDING', 'RETRY');
