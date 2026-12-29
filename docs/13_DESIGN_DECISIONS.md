# Design decisions and limits

Keep the transaction owner explicit. OrderServiceImpl has no transaction, OrderTransactions owns each locked step, and Journal requires an existing transaction. DeliveryQueue accepts only two internal table identifiers. External data uses SQL parameters. RequestContext generates correlation IDs and KafkaOrders logs event IDs and attempts.

~~~
SQL boundary A -> remote effect -> SQL boundary B
lock order -> inspect state -> update -> journal -> commit
~~~

## Implementation excerpt

~~~
@Transactional(isolation=Isolation.READ_COMMITTED)
~~~

## Failure and trade-off

A clean transaction cannot guarantee exactly-once remote effects. Avoid wrapping checkout in an ambient transaction. A single scheduler pool can saturate when providers stall. The order lock serializes state changes but cannot undo an already accepted provider action. Short timeouts, leases and manual review limit the damage.

## Reproduce and debug

For a stuck order inspect payment_intent state, due and attempts; then inspect refund_request or outbox by order ID. Never reset jobs before checking provider evidence. Use only data you are authorized to inspect.

## Interview practice

### Why not keep payment and shipping in one state column?

A shipping state says which operational action is allowed. A settlement state describes money movement. An order can be cancelled while a refund is pending. Separating them makes the valid combinations explicit and prevents shipping logic from handling bank delays.

## Exercise

Write a consistency query that flags a shipped order with an unpaid Razorpay payment.
