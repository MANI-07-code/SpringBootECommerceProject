package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.Repository.OrderRepository;
import com.springBoot.ecommerce.events.Journal;
import com.springBoot.ecommerce.model.Order;
import com.springBoot.ecommerce.payload.OrderDTO;
import com.springBoot.ecommerce.util.AuthUtil;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.springBoot.ecommerce.events.OrderEvent.Kind.*;

@Service
@RequiredArgsConstructor
@Transactional(isolation=Isolation.READ_COMMITTED)
public class OrderLifecycle {
    private final OrderRepository orders;
    private final OrderTransactions tx;
    private final AuthUtil auth;
    private final Journal journal;
    private final JdbcTemplate db;
    private static final Map<String,String> NEXT = Map.of("CONFIRMED","PROCESSING","PROCESSING","SHIPPED","SHIPPED","DELIVERED");

    private Order lock(long id) {
        return orders.findLockedByOrderId(id).orElseThrow(() -> new APIException("Order unavailable"));
    }

    private boolean role(String name) {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_"+name));
    }

    public String advance(long id,String target) {
        var order = lock(id);
        Long actor = auth.loggedInUserId();
        if (!role("ADMIN") && (!role("SELLER") || order.getOrderItems().isEmpty() ||
                order.getOrderItems().stream().anyMatch(i -> !actor.equals(i.getSellerSnapshot()))))
            throw new AccessDeniedException("Order unavailable");
        if (!target.equals(NEXT.get(order.getOrderStatus()))) throw new APIException("Invalid order transition");
        order.setOrderStatus(target);
        journal.record(order,"user:"+actor,switch(target) {
            case "PROCESSING" -> OrderProcessing;
            case "SHIPPED" -> OrderShipped;
            case "DELIVERED" -> OrderDelivered;
            default -> throw new APIException("Invalid state");
        });
        return target;
    }

    @com.springBoot.ecommerce.catalog.CatalogWrite
    public OrderDTO cancelConfirmed(long id) {
        var actor = auth.loggedInUser();
        var order = lock(id);
        if (!actor.getEmail().equals(order.getEmail())) throw new AccessDeniedException("Order unavailable");
        if ("CANCELLED".equals(order.getOrderStatus())) return tx.view(order);
        if (!"CONFIRMED".equals(order.getOrderStatus())) throw new APIException("Cancellation window closed");
        if ("PAID".equals(order.getPayment().getPgStatus())) {
            // One full refund per order. Never accept an amount from a customer.
            if (db.queryForObject("select count(*) from refund_request where order_id=?",Integer.class,id)>0)
                throw new APIException("Already refunded or requested");
            db.update("insert into refund_request(order_id,receipt,amount,state,due,attempts) values(?,?,?,'REQUESTED',0,0)",
                    id,UUID.randomUUID().toString(),order.getTotalAmount());
            order.getPayment().setPgStatus("REFUND_PENDING");
        } else if ("DUE".equals(order.getPayment().getPgStatus())) order.getPayment().setPgStatus("VOID");
        else throw new APIException("Payment needs review");
        tx.restore(order);
        order.setOrderStatus("CANCELLED");
        journal.record(order,"user:"+actor.getUserId(),OrderCancelled);
        return tx.view(order);
    }

    public List<Map<String,Object>> timeline(long id) {
        tx.lookup(id,auth.loggedInEmail());
        return db.queryForList("select status,actor,occurred from order_history where order_id=? order by seq",id);
    }
}
