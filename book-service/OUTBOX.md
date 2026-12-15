# Borrow event delivery

Run User Service first to apply its history migration and declare the RabbitMQ queue, then start Book Service. Both need the same exchange and routing keys. No new infrastructure is required.

A loan and its outbox record commit together. A worker polls once a second for up to 20 events. On failure it retries after 5, 10, 20 and 40 seconds. The fifth failed attempt leaves a FAILED row. Each send has a stable message ID and a separate broker confirmation ID. A crash after broker confirmation can cause redelivery. User Service uses the original borrow ID as its unique key and never changes a returned loan back to borrowed.

PUBLISHED means the broker acknowledged the message without returning it as unroutable. Check the consumer logs and dead letter queue for processing failures. The hourly cleanup deletes only PUBLISHED rows older than seven days. History in User Service has its own lifetime.

## Inspect and replay

In Kibana filter for `operation: "Outbox.failed"`. Use the correlation ID to find the original request. In DataGrip connect to the Book Service database and inspect failed rows.

```sql
SELECT id, borrow_id, event_type, correlation_id, attempts, last_error, created_at
FROM borrow_outbox WHERE status = 'FAILED' ORDER BY created_at;
```

Fix the broker, routing or payload problem first. Run this statement with the selected event UUID as the DataGrip parameter. Commit if auto-commit is disabled. An empty result means the event was not eligible.

```sql
UPDATE borrow_outbox
SET status = 'PENDING', attempts = 0, next_attempt_at = now(), last_error = NULL
WHERE id = CAST(:event_id AS uuid) AND status = 'FAILED'
RETURNING id, status;
```

Verify the same ID reaches PUBLISHED and check the corresponding borrow_id in User Service. Never reset all rows to retry a single event.

## Existing installations

Legacy borrow_history IDs were generated independently. Before upgrading a database with open loans, reconcile those rows with the original borrows.id in Book Service and populate borrow_history.borrow_id after the migration. Never infer the link from identical local primary keys. Unlinked old rows can otherwise remain open alongside a new returned history row. Deploy both changes together and retain the Book Service ID sequence across restores.
