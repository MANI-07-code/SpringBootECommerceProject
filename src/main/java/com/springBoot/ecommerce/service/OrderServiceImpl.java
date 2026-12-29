package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.payload.*;
import com.springBoot.ecommerce.events.DeliveryQueue;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.scheduling.annotation.Scheduled;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderServiceImpl implements OrderService {
    private final OrderTransactions tx;
    private final PaymentLinks links;
    private final JdbcTemplate db;

    public OrderDTO placeOrder(String email,String method,OrderRequestDTO request,String key) {
        var reservation = tx.reserveCheckout(email,method,request,key);
        var order = reservation.order();
        if (reservation.createReference()==null) return order;
        PaymentLinks.Link link;
        try {
            link = links.create(reservation.createReference(),order.totalAmount());
        } catch (APIException rejected) {
            tx.rejected(order.orderId(),email);
            throw rejected;
        } catch (ResponseStatusException failure) {
            if (failure.getStatusCode().value()==503) tx.rejected(order.orderId(),email);
            throw failure;
        }
        try {
            return tx.apply(order.orderId(),link,true);
        } catch (APIException invalid) {
            if (link!=null && "created".equals(link.status()) && link.amount_paid()==0
                    && reservation.createReference().equals(link.reference_id())) tx.rejected(order.orderId(),email);
            throw invalid;
        }
    }

    public List<OrderDTO> history(String email) { return tx.history(email); }
    public void webhook(String linkId) { refresh(null,tx.byLink(linkId)); }

    public OrderDTO refresh(String email,Long id) {
        var current = tx.lookup(id,email);
        if (!"PAYMENT_PENDING".equals(current.order().orderStatus())) return current.order();
        String link = current.order().payment().linkId();
        return tx.apply(id,link==null ? links.find(current.reference()) : links.fetch(link),false);
    }

    @Scheduled(fixedDelay=15000)
    public void reconcileDue() {
        long now = System.currentTimeMillis();
        for (Long id : db.queryForList("""
                select order_id from payment_intent where state='WAITING' and due<=? order by due limit 20
                """,Long.class,now)) {
            if (db.update("update payment_intent set due=?,attempts=attempts+1 where order_id=? and state='WAITING' and due<=?",
                    now+60000,id,now)!=1) continue;
            int attempt = db.queryForObject("select attempts from payment_intent where order_id=?",Integer.class,id);
            try {
                refresh(null,id);
            } catch (RuntimeException unavailable) {
                db.update("update payment_intent set due=?,state=? where order_id=? and state='WAITING' and attempts=?",
                        DeliveryQueue.retryAt(attempt),attempt>=6?"MANUAL":"WAITING",id,attempt);
                log.warn("payment_unresolved orderId={} attempt={}",id,attempt);
            }
        }
    }
}
