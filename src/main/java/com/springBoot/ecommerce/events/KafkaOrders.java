package com.springBoot.ecommerce.events;

import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.*;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name="shop.kafka",havingValue="true")
@RequiredArgsConstructor
@Slf4j
public class KafkaOrders {
    @org.springframework.beans.factory.annotation.Value("${shop.topic:shop.orders.v1}")
    private String topic;
    private final KafkaTemplate<String,String> kafka;
    private final DeliveryQueue queue;
    private final ObjectMapper json;
    private final Inbox inbox;

    @Bean NewTopic ordersTopic() { return TopicBuilder.name(topic).partitions(3).replicas(1).build(); }
    @Bean NewTopic deadTopic() { return TopicBuilder.name(topic+".dlt").partitions(3).replicas(1).build(); }

    @Bean DefaultErrorHandler errors() {
        return new DefaultErrorHandler((record,ex) -> {
            String location = record.topic()+"-"+record.partition()+"-"+record.offset();
            // Do not propagate raw poison payloads, exception messages or headers.
            try {
                kafka.send(topic+".dlt",location,"rejected:"+location).get(10,TimeUnit.SECONDS);
                log.warn("event_rejected location={}",location);
            } catch (Exception failure) {
                if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
                throw new IllegalStateException("Dead letter unavailable");
            }
        },new FixedBackOff(500,3));
    }

    @KafkaListener(topics="${shop.topic:shop.orders.v1}",groupId="${shop.group:shop-notifications-v1}")
    public void receive(org.apache.kafka.clients.consumer.ConsumerRecord<String,String> record) {
        OrderEvent event = json.readValue(record.value(),OrderEvent.class);
        if (!Long.toString(event.orderId()).equals(record.key())) throw new IllegalArgumentException("Order key mismatch");
        inbox.accept(event);
    }

    @Scheduled(fixedDelayString="${shop.publish-delay:1000}")
    public void publish() {
        for (int i=0;i<25;i++) {
            var next = queue.claim(DeliveryQueue.Queue.outbox);
            if (next.isEmpty()) return;
            var job = next.get();
            try {
                kafka.send(topic,String.valueOf(job.event().orderId()),json.writeValueAsString(job.event()))
                        .get(10,TimeUnit.SECONDS);
                queue.finish(job,true,false);
                log.info("published eventId={} attempt={}",job.event().eventId(),job.attempt());
            } catch (Exception failure) {
                if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
                queue.finish(job,false,false);
                log.warn("publish_failed eventId={} attempt={}",job.event().eventId(),job.attempt());
                return;
            }
        }
    }

    @Scheduled(fixedDelay=86400000, initialDelay=60000)
    public void expire() { queue.cleanup(); }
}
