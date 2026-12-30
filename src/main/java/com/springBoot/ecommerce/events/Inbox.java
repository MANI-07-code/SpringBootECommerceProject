package com.springBoot.ecommerce.events;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import static com.springBoot.ecommerce.events.OrderEvent.Kind.*;

@Service
@RequiredArgsConstructor
public class Inbox {
    private final JdbcTemplate db;

    @Transactional
    public void accept(OrderEvent event) {
        String id = event.eventId().toString();
        // Concurrent duplicates serialize on the unique key. Retry observes the winner.
        if (db.queryForObject("select count(*) from processed_event where event_id=?",Long.class,id)>0) return;
        long now = System.currentTimeMillis();
        db.update("insert into processed_event(event_id,processed) values(?,?)",id,now);
        if (Set.of(OrderConfirmed,PaymentCompleted,OrderCancelled,OrderShipped,RefundCompleted).contains(event.type()))
            db.update("insert into notification(event_id,order_id,event_type,state,attempts,due) values(?,?,?,'READY',0,?)",
                    id,event.orderId(),event.type().name(),now);
    }
}
