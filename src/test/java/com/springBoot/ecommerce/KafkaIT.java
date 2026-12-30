package com.springBoot.ecommerce;

import com.springBoot.ecommerce.events.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"shop.kafka=true","shop.topic=shop.it.orders.v1","shop.group=shop-it-v1","spring.kafka.bootstrap-servers=127.0.0.1:${SHOP_KAFKA_PORT:19091}",
        "spring.kafka.listener.auto-startup=true"})
@ActiveProfiles("test")
class KafkaIT extends IsolatedDatabase {
    @Autowired KafkaOrders relay;
    @Autowired JdbcTemplate db;
    @Autowired KafkaTemplate<String,String> kafka;
    @Autowired DeliveryQueue queue;
    @Autowired Inbox inbox;

    @Test void duplicateAfterCrashAndPoisonRecord() throws Exception {
        long id = 8000000 + new java.util.Random().nextInt(1000000);
        String event = UUID.randomUUID().toString();
        db.update("insert into payments(payment_id,payment_method) values(?,'COD')",id);
        db.update("insert into orders(order_id,email,request_key,payment_id,total_amount,order_status) values(?,'it@example.org',?,?,1,'CONFIRMED')",id,event,id);
        db.update("insert into outbox(event_id,order_id,event_type,occurred,state,attempts,due) values(?,?,'OrderConfirmed',1,'READY',0,0)",event,id);
        var first = queue.claim(DeliveryQueue.Queue.outbox).orElseThrow();
        assertTrue(queue.claim(DeliveryQueue.Queue.outbox).isEmpty());
        db.update("update outbox set due=0 where event_id=?",event);
        var offline = org.mockito.Mockito.mock(KafkaTemplate.class);
        org.mockito.Mockito.when(offline.send(org.mockito.Mockito.anyString(),org.mockito.Mockito.anyString(),
                org.mockito.Mockito.anyString())).thenReturn(java.util.concurrent.CompletableFuture.failedFuture(
                new IllegalStateException("broker unavailable")));
        var failed = new KafkaOrders(offline,queue,new tools.jackson.databind.ObjectMapper(),inbox);
        org.springframework.test.util.ReflectionTestUtils.setField(failed,"topic","shop.it.orders.v1");
        failed.publish();
        assertEquals("READY",db.queryForObject("select state from outbox where event_id=?",String.class,event));
        assertTrue(queue.claim(DeliveryQueue.Queue.outbox).isEmpty());
        db.update("update outbox set due=0 where event_id=?",event);
        var crashed = queue.claim(DeliveryQueue.Queue.outbox).orElseThrow();
        var rejected = kafka.send("shop.it.orders.v1",String.valueOf(id),"invalid").get().getRecordMetadata();
        kafka.send("shop.it.orders.v1",String.valueOf(id),new tools.jackson.databind.ObjectMapper()
                .writeValueAsString(crashed.event())).get();
        db.update("update outbox set due=0 where event_id=?",event);
        relay.publish();
        queue.finish(crashed,false,false);
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(45)).until(() ->
                db.queryForObject("select count(*) from notification where event_id=?",Integer.class,event)==1);
        String location = rejected.topic()+"-"+rejected.partition()+"-"+rejected.offset();
        var settings = java.util.Map.<String,Object>of(
                "bootstrap.servers",kafka.getProducerFactory().getConfigurationProperties().get("bootstrap.servers"),
                "enable.auto.commit",false);
        try (var consumer = new org.apache.kafka.clients.consumer.KafkaConsumer<>(settings,
                new org.apache.kafka.common.serialization.StringDeserializer(),
                new org.apache.kafka.common.serialization.StringDeserializer())) {
            var parts = consumer.partitionsFor("shop.it.orders.v1.dlt",java.time.Duration.ofSeconds(10)).stream()
                    .map(p -> new org.apache.kafka.common.TopicPartition(p.topic(),p.partition())).toList();
            consumer.assign(parts);
            consumer.seekToBeginning(parts);
            boolean found = false;
            for (int attempt=0; attempt<15 && !found; attempt++) {
                for (var record : consumer.poll(java.time.Duration.ofSeconds(1))) {
                    if (location.equals(record.key())) {
                        assertEquals("rejected:"+location,record.value());
                        found = true;
                    }
                }
            }
            assertTrue(found,"Missing dead letter for this specific rejected offset");
        }
        inbox.accept(crashed.event());
        assertEquals(1,db.queryForObject("select count(*) from notification where event_id=?",Integer.class,event));
        assertEquals("DONE",db.queryForObject("select state from outbox where event_id=?",String.class,event));
    }
}
