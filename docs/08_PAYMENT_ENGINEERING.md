# Durable checkout and reconciliation

OrderServiceImpl orchestrates short OrderTransactions methods. reserveCheckout locks the user and products, writes payment_intent with a UUID reference, records the order and empties the cart. Only after commit does PaymentLinks call the test provider. apply takes a fresh order lock, validates INR, paise, reference and link ID and records a terminal transition once.

~~~
reserveCheckout -> commit -> POST payment_links -> apply -> commit
lost response -> lookup by reference -> reconcile -> confirmed or cancelled
~~~

## Implementation excerpt

~~~
var reservation = tx.reserveCheckout(email,method,request,key);
~~~

## Failure and trade-off

A timeout can mean the provider succeeded. Keep stock reserved and resolve by reference rather than issue another create. A definite local rejection compensates stock and restores missing cart lines. Repeated checkout keys reuse the existing order. Open links are polled every two minutes. Six unresolved scheduled failures require manual review. Check the reference and provider settlement before retrying via authenticated refresh. No timer alone releases stock.

## Reproduce and debug

Run lostCreationResponseIsResolvedByReference. The mock verifies a committed intent with no active transaction. Check webhook signatures on raw bytes in PaymentLinksTests. Provider calls are mocked and actual sandbox behavior remains unverified.

## Interview practice

### Why recheck inside the second lock?

A callback and a poll may both fetch the same paid or expired response. The first writer transitions the order. The second observes a terminal state and must avoid repeating the event or inventory change.

## Exercise

Simulate a wrong currency and verify the order remains pending, then resolve with the correct provider response.
