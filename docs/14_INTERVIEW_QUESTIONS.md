# Interview drills

Use a concrete request as evidence. Start with the invariant, name the transaction owner, describe an interleaving and finish with an assertion. ShopFlowTests, InboxTests and KafkaIT provide small examples you can explain on a whiteboard.

~~~
Buyer A reserves the last unit and commits.
Buyer B acquires the lock and sees zero.
Expected outcome: one order, zero remaining units.
~~~

## Implementation excerpt

~~~
@Lock(LockModeType.PESSIMISTIC_WRITE)
~~~

## Failure and trade-off

Why is a stock check followed by a save unsafe? Two readers can both see one unit. Even a non-negative constraint can miss a lost update if both write zero. PESSIMISTIC_WRITE serializes the read and the decrement. Sorting product IDs reduces deadlocks in multi-line orders, but transaction retries may still be needed.

## Reproduce and debug

Why can an expired link restore inventory twice? Two deliveries could both read PAYMENT_PENDING before either saves. OrderTransactions.apply reacquires the row lock and rechecks the state. An early terminal return stops the second restoration. Demonstrate this with expiryReleasesOnce.

## Interview practice

### What happens if the consumer commits SQL and crashes before offset commit?

Kafka redelivers. Inbox sees the committed processed_event key, returns successfully and the offset advances. If the SQL transaction had failed instead, neither the marker nor the notification would exist. A retry could still perform the work. Permanent poison records move to a dead-letter topic after bounded retries.

## Exercise

Explain why deleting processed_event rows earlier than the replay horizon changes your guarantee. Then compare token reuse detection with duplicate event handling.
