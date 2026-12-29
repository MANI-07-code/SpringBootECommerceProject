# Asynchronous Brevo delivery

Inbox saves a notification for confirmation, payment, cancellation, shipping or refund. MailWorker resolves the recipient from orders just before delivery. Brevo.title selects a template. The event contains no email address. Keep SHOP_MAIL false unless sending is explicitly approved. BREVO_SENDER and BREVO_API_KEY belong in secret configuration.

~~~
Kafka -> Inbox -> notification -> claim -> Brevo.send -> DONE / READY / MANUAL
~~~

## Implementation excerpt

~~~
"headers",Map.of("idempotencyKey",event.eventId().toString()),
~~~

## Failure and trade-off

429 and 5xx are retried. Ambiguous transport failures and permanent errors require review. DONE means provider acceptance only. A crash after acceptance can cause another attempt. The UUID idempotency key helps within Brevo's limited batch window. Check the provider dashboard before retrying a manual row.

## Reproduce and debug

Run MailTests with mocks. Inspect the job ID, attempt count and state only. Do not enable real mail for test orders. Provider reference https://developers.brevo.com/docs/heterogenous-versions-batch-emails

## Interview practice

### Why separate consumer and sender?

The consumer commits a short database transaction without holding a partition during a slow network call. This requires a second queue and may reorder independent emails, but isolates provider outages.

## Exercise

Add a delivery-receipt table and test a duplicate receipt without sending a message.
