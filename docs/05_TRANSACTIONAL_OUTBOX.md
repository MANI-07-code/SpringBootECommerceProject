# Atomic writes and at-least-once delivery

Journal uses the current JPA transaction through JdbcTemplate. DeliveryQueue claims the oldest unfinished event per order with SKIP LOCKED. A 60-second lease marks the job SENDING. A separate Kafka send runs after commit. Only the current lease holder may mark the row DONE.

~~~
business change + outbox -> commit -> claim -> send -> acknowledge
Kafka -> Inbox.accept -> processed_event + notification -> commit
~~~

## Implementation excerpt

~~~
@Transactional(propagation=Propagation.MANDATORY)
public class Journal
~~~

## Failure and trade-off

A crash after publish can resend the same ID. Inbox reserves the unique key and saves work atomically. Six attempts with exponential delays and jitter lead to MANUAL. Check the broker and business state before resetting a manual row. Cleanup keeps completed events 14 days, completed mail 30 days and processed IDs at least 90 days. Never replay older events without separate deduplication.

## Reproduce and debug

Run InboxTests and KafkaIT. Stop at DeliveryQueue.finish and compare the database lease with the worker lease. An expired owner cannot overwrite the replacement result.

## Interview practice

### Does producer idempotence make the whole workflow exactly once?

Producer sequencing protects Kafka retries inside its own scope. A SQL commit and remote email delivery have different failure boundaries. A durable inbox limits duplicate database effects within the retention window. External delivery remains uncertain after a lost response.

## Exercise

Run two concurrent claims and check that one order is never claimed by both while the lease is valid.
