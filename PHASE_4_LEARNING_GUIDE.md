# Phase 4 | Engineering the shop

## 01   Follow one order
### Why start at checkout?
A shopper can click twice or lose a network response. The server must preserve one financial decision. Start in OrderController.orderProduct, follow OrderServiceImpl.placeOrder, then open OrderTransactions.reserveCheckout. The service locks the user, looks up the checkout key, checks ownership and reserves inventory in product ID order.

### Read this line in OrderTransactions
```
coupons.redeem(order,request.couponCode());
```
The cart has already been priced from locked products. The payment intent and order snapshot still have to be written. A rejected coupon throws inside the same transaction, so the stock change rolls back. The provider call happens after this transaction commits.

### Trace a real example
One notebook at INR 199.99 with a 10 percent product discount costs 179.99. Another 10 percent coupon capped at INR 10 removes exactly 10.00. The order total is 169.99. Repeating the same key returns the same order. Changing the coupon under that key is rejected.

### Interview question
Why lock the coupon if the customer is already locked? Two customers have different user rows. Only the shared coupon row serializes their use of the last redemption. Read concurrentCouponRedemption in ShopFlowTests and check the losing customer's inventory rollback.

## 02   Reviews and saved products
### What makes a purchase verifiable?
FeedbackController.create joins orders to order_items, restricts the query to the current email and product, and requires DELIVERED. A buyer supplies a product identifier and rating. The server obtains the user identifier from AuthUtil. This prevents clients from selecting another reviewer.

### V8 database constraint
```
UNIQUE(user_id,product_id)
```
The constraint belongs to product_review. A composite primary key plays the same role for wishlist. Saving a product twice returns success without a second row. A second review requires editing the original. Editing a moderated review keeps its current visibility.

### Check the read model
The public list filters visible reviews, orders by review_id and returns at most 50. Its average uses the whole visible set, independent of the cursor. A customer can remove only their own saved row. The admin visibility endpoint requires ROLE_ADMIN.

### Interview question
Why use a database constraint in addition to a Java check? Two writers might check before either inserts. The database remains the last line of defense if a later code path omits the user lock. Compare the API tests with schemaRelationshipsAndUniqueKeys.

## 03   Shipping and invoices
### Track the same shipment
OrderLifecycle.advance locks the order. A seller must own every verified seller snapshot. Multi-seller orders need an administrator. Moving into SHIPPED records a history row and an outbox event. The row sequence gives the internal tracking reference. Existing integrations may deliver directly or report OUT_FOR_DELIVERY first.

### Actual transition mapping
```
case "OUT_FOR_DELIVERY" -> OrderOutForDelivery;
```
The history entry and event are written in the order transaction. A rollback removes both. The shipment lookup uses the original SHIPPED row, so a later delivery changes the current status without changing the tracking reference.

### Make the invoice reproducible
InvoiceController.download restricts lookup to the customer or an administrator. It reads item names, quantities, prices and the original address from the order. Product discounts are already included. Coupon discounts appear separately. Payment status reflects the current record. The download disables storage in shared caches.

### Interview question
What happens if a seller renames a product? The PDF keeps the old name. The test invoiceUsesOrderSnapshots edits the catalog and extracts the PDF text. The invoice is a purchase summary. Tax rules and full multilingual font coverage still require work.

## 04   Returns and money
### Reserve the right to return
Returns.request locks the delivered order. It checks the recorded delivery time, compares the request key and sums all non-rejected units for that product. A request can cover part or all of one line. Repeat for other lines in a multi-product order. Approval alone never restores inventory.

### Read the allocation in Returns.initiate
```
var amount=gross.multiply(order.getTotalAmount())
    .divide(subtotal,2,RoundingMode.HALF_UP).subtract(issued);
```
The expression is wrapped here for readability. Gross is the sum of received goods at their purchase prices. Multiply by the ratio of the discounted order total to subtotal, then subtract amounts already allocated. For three equal items totaling INR 10 after a coupon, the refunds become 3.33, 3.34 and 3.33.

### What if the provider times out?
ReturnRefundWorker commits a claim before dispatch. A later attempt looks up the original receipt. The worker checks amount, currency, provider payment and refund identity before settlement. Missing capture evidence, including cash payments, requires manual handling. Never infer that a timeout means a transfer failed.

### Interview question
Why can one order have several return refunds? The original cancellation worker expects a single full refund. A distinct receipt per received return supports partial quantities while preserving the cancellation workflow. Inspect oneReturnOneRefund for the concurrent last-unit case.

## 05   Accounts and notifications
### Keep secrets out of queues
AccountController accepts email requests under CSRF protection. The account endpoint returns 202 for unknown and known addresses. Sessions.allow limits the source address. AccountActions also throttles duplicate requests for the same account and purpose. Existing users start unverified and retain their login access.

### Generate the code at delivery time
```
random.nextBytes(secret);
```
AccountMail sends an event UUID to shop.account.v1. AccountActions.issue generates 32 random bytes and stores a SHA-256 digest. The raw code exists only for delivery and confirmation. A repeated event cannot claim the same row. Messages expire 15 minutes after the original request. The worker requires Kafka, workers and mail to be enabled.

### Follow reset completion
Confirmation locks the user, checks purpose and expiry, consumes the code and invalidates sibling requests. A password reset stores the encoded password and revokes the user's SQL sessions in the same transaction. Access-token validation consults SQL even when Redis is unavailable.

### Interview question
Why avoid storing the raw code for retries? A database or broker reader could otherwise complete a reset. The tradeoff is that a crash between issuance and delivery may require a fresh request. The offline test uses a mocked Brevo sender. No actual recipient is needed.

## 06   Operations and troubleshooting
### Read the dashboard
Open Grafana and check up for the shop target first. HTTP errors alongside rising latency point to a request-path issue. A growing outbox with a flat retained-event count suggests a publishing or consumption problem. Correlate with broker health. A checkout request counter includes retries and is unsuitable for revenue reporting.

### Reproduce the lock investigation
```
@Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
```
The queue claim uses this isolation setting. In the disposable MySQL run, delivery held an order lock while inserting the next outbox event. A worker held an index gap lock and waited on the order. Reducing gap locking for claims allowed the retry to finish. Row leases and predecessor checks still guard dispatch order.

### Compare analytics to an invoice
AnalyticsController.report groups by purchase date. Delivered sales count fulfilled orders. Net collections count paid orders less completed refunds, including partial return refunds. A confirmed paid order can contribute to collections before delivery. Product counts and inventory describe the present catalog.

### Interview question
Which evidence would you show before a rollout? Compare H2 coverage with MySQL upgrades, live API assertions, Kafka delivery, a healthy metrics scrape and the scanned package inventory. Review the verification report for evidence gaps. A passing unit suite cannot substitute for the live lock test.

## 07   Cash evidence and recovery
### When is cash really collected?
Delivery and collection are separate events. CashController.record locks a delivered COD order and checks that an administrator supplied the exact outstanding amount and a unique physical receipt reference. V12 appends the evidence and actor to cod_evidence. The status changes in the same transaction. The application cannot authenticate a paper receipt independently.

### Review a refund
RefundPolicy.validReturns checks units against immutable lines and recomputes the cumulative discounted entitlement. An INR 179.99 product with another ten percent off costs INR 161.99. A receipt for INR 169.99 must fail. Confirm receipt of goods separately from cash reimbursement. ReturnRefundWorker rechecks evidence before accepting a provider result.

### What closes the sign-in race?
```
select password from users where user_name=? for update
```
Sessions.loginAuthenticated compares the authenticated password hash with the locked user record. If reset completed first, the old login is stale. If login completed first, reset revokes the new session as well. No secret belongs in application logs.

### Interview question
Why test a restore when the dump command succeeds? A dump is only useful if a fresh schema can load it. Freeze writes, import into an empty isolated schema, export with identical ordering and compare digests. Validate relationships, totals and migration history before resuming service.
