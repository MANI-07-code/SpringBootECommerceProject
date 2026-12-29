# Fulfillment, cancellation and refunds

OrderLifecycle.advance locks the order and checks the next state and seller snapshots. A seller may advance an entire order only when every line belongs to that seller. Mixed orders and unknown sellers require an administrator. Owner cancellation is allowed before processing. An open payment link must first be cancelled at the provider. Order history records actor IDs and epoch milliseconds.

~~~
PAYMENT_PENDING -> CONFIRMED -> PROCESSING -> SHIPPED -> DELIVERED
PAYMENT_PENDING or CONFIRMED -> CANCELLED
REQUESTED -> CHECKING -> COMPLETED / FAILED / MANUAL
~~~

## Implementation excerpt

~~~
if (!target.equals(NEXT.get(order.getOrderStatus()))) throw new APIException("Invalid order transition");
~~~

## Failure and trade-off

RefundWorker claims one full refund using the order primary key and an immutable receipt. It never takes a customer amount. An uncertain POST is followed by reads by payment and receipt, never another automatic POST. Missing provider IDs, mismatches and exhausted retries require investigation. An external refund outside this application requires operator reconciliation. Partial refunds and returns are separate future workflows.

## Reproduce and debug

Run ownerCancelsCodOnce, enforceFulfilmentAndOwnership and paidCancellationReconcilesLostRefundResponse. Inspect refund_request and outbox and check stock after a second cancellation.

## Interview practice

### Why separate order and refund states?

Fulfillment must stop immediately even when a bank has not yet returned the funds. CANCELLED with REFUND_PENDING describes both facts and prevents a slow refund from authorizing shipping or a second stock release.

## Exercise

Add a multi-item return using independent line limits and test concurrent attempts to refund the same line.
