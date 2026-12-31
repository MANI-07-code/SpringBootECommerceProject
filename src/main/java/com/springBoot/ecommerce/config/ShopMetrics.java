package com.springBoot.ecommerce.config;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
public class ShopMetrics {
    private final JdbcTemplate db;
    private final MeterRegistry registry;
    private final ConcurrentHashMap<String,AtomicLong> values=new ConcurrentHashMap<>();

    private void sample(String metric,String sql) {
        values.computeIfAbsent(metric,key->registry.gauge(key,new AtomicLong())).set(db.queryForObject(sql,Long.class));
    }
    @Scheduled(fixedDelay=30000)
    public void collect() {
        sample("shop.outbox.pending","select count(*) from outbox where state in ('READY','SENDING')");
        sample("shop.outbox.manual","select count(*) from outbox where state='MANUAL'");
        sample("shop.notification.manual","select count(*) from notification where state='MANUAL'");
        sample("shop.orders.processing","select count(*) from orders where order_status='PROCESSING'");
        sample("shop.kafka.processed","select count(*) from processed_event");
        sample("shop.payments.manual","select count(*) from payment_intent where state='MANUAL'");
    }
}
