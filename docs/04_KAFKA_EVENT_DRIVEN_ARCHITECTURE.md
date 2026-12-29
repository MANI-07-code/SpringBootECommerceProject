# Kafka order stream

Journal emits a compact OrderEvent. KafkaOrders sends JSON to shop.orders.v1 using the decimal order ID as key. Three partitions allow unrelated orders to progress concurrently. The shop-notifications-v1 group commits offsets after a record is handled. Keep the partition count stable when order matters.

~~~
{"version":1,"eventId":"<uuid>","orderId":42,"type":"OrderConfirmed","occurred":1700000000000}
~~~

## Implementation excerpt

~~~
kafka.send(topic,String.valueOf(job.event().orderId()),json.writeValueAsString(job.event()))
~~~

## Failure and trade-off

A broker acknowledgement can be lost. The durable event ID survives retries. Invalid JSON or a mismatched order key is retried and routed to shop.orders.v1.dlt as a source location. Inspect the original partition and offset before topic retention expires. Single broker replication is for local development.

## Reproduce and debug

Run KafkaIT against a fresh broker. Its topic is shop.it.orders.v1 with a dedicated shop-it-v1 group. Inspect the group offsets and DLT with kafka-consumer-groups.sh and kafka-console-consumer.sh inside the Kafka service. Debug KafkaOrders.receive and Inbox.accept.

## Interview practice

### Does a keyed topic guarantee global ordering?

No. Only records within one partition are ordered. The outbox blocks later events for an order until earlier events are acknowledged. A manual failure stalls that order for investigation.

## Exercise

Extend OrderEvent with an optional field and prove that a version 1 consumer can still read it.
