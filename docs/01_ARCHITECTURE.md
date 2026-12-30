# A modular shop in one process

One Spring Boot application handles HTTP requests and scheduled work. Keeping the existing model and services lets checkout, stock and the event journal share a local transaction. Spring dependency injection separates provider adapters from business rules. MySQL owns orders, stock and sessions. Redis stores disposable views and revocation markers.

~~~
Client -> Security filter -> Controller -> Service -> MySQL
                              |             |          |
                           Catalog       Payment      outbox
                              |             |          |
                            Redis       Razorpay     publisher
                                                       |
Brevo <- MailWorker <- notification <- Inbox <- Kafka orders v1
~~~

## Implementation excerpt

~~~
journal.record(order,"user:"+user.getUserId(),OrderCreated);
~~~

## Failure and trade-off

Shared compute simplifies deployment but workers can compete with HTTP traffic. Index queues and monitor database pool saturation, the oldest ready event, delivery retries and manual payment reviews. External systems do not participate in a MySQL rollback.

## Reproduce and debug

Start with chapter 12. Set breakpoints in OrderController.orderProduct, OrderTransactions.reserveCheckout and Journal.emit. Place a COD order. Follow its ID to the outbox and the notification row. Leave email disabled.

## Interview practice

### Why keep a modular monolith?

One deployment supports SQL transactions across the current aggregates. Explicit seams still allow independent tests and asynchronous work. Physical separation would add network failures and require compensating actions across services before the team has a reason to accept that cost.

## Exercise

Draw the transaction boundaries on this diagram. Label each network call that can return an ambiguous result.
