package com.springBoot.ecommerce.events;

import com.springBoot.ecommerce.model.Order;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
@Transactional(propagation=Propagation.MANDATORY)
public class Journal {
    private final JdbcTemplate db;

    public void record(Order order,String actor,OrderEvent.Kind type) {
        db.update("insert into order_history(order_id,status,actor,occurred) values(?,?,?,?)",
                order.getOrderId(),order.getOrderStatus(),actor,System.currentTimeMillis());
        emit(order.getOrderId(),type);
    }

    public void emit(long order,OrderEvent.Kind type) {
        db.update("""
                insert into outbox(event_id,order_id,event_type,occurred,state,attempts,due)
                values(?,?,?,?,'READY',0,0)
                """,UUID.randomUUID().toString(),order,type.name(),System.currentTimeMillis());
    }
}
