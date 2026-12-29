package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.events.*;
import com.springBoot.ecommerce.Repository.OrderRepository;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class RefundWorker {
    private final JdbcTemplate db;
    private final PaymentLinks links;
    private final OrderRepository orders;
    private final TransactionTemplate tx;
    private final Journal journal;

    private record Job(long id,String payment,String receipt,BigDecimal amount,int attempt,String providerId) {}

    @Scheduled(fixedDelay=15000)
    public void process() {
        long now = System.currentTimeMillis();
        var jobs = db.query("""
                select r.*,p.provider_payment from refund_request r join payment_intent p on p.order_id=r.order_id
                where r.state in ('REQUESTED','CHECKING') and r.due<=? order by r.due limit 10
                """,(rs,i) -> new Job(rs.getLong("order_id"),rs.getString("provider_payment"),rs.getString("receipt"),
                rs.getBigDecimal("amount"),rs.getInt("attempts")+1,rs.getString("provider_id")),now);
        for (var job : jobs) {
            if (db.update("""
                    update refund_request set state='CHECKING',due=?,attempts=?
                    where order_id=? and attempts=? and due<=? and state in ('REQUESTED','CHECKING')
                    """,now+60000,job.attempt(),job.id(),job.attempt()-1,now)!=1) continue;
            try {
                long amount = PaymentLinks.paise(job.amount());
                var refund = links.refund(job.payment(),job.receipt(),amount,job.attempt()==1);
                if (!job.receipt().equals(refund.receipt()) || !job.payment().equals(refund.payment_id())
                        || !"INR".equals(refund.currency()) || amount!=refund.amount()
                        || !refund.id().matches("rfnd_[A-Za-z0-9]+")
                        || (job.providerId()!=null && !job.providerId().equals(refund.id()))) {
                    postpone(job,true);
                    continue;
                }
                tx.executeWithoutResult(status -> settle(job,refund));
            } catch (RuntimeException ambiguous) {
                postpone(job,false);
            }
        }
    }

    private void postpone(Job job,boolean manual) {
        db.update("update refund_request set due=?,state=? where order_id=? and attempts=? and state='CHECKING'",
                DeliveryQueue.retryAt(job.attempt()),manual || job.attempt()>=6?"MANUAL":"CHECKING",job.id(),job.attempt());
    }

    private void settle(Job job,PaymentLinks.Refund result) {
        var order = orders.findLockedByOrderId(job.id()).orElseThrow();
        if (!"CANCELLED".equals(order.getOrderStatus()) || job.amount().compareTo(order.getTotalAmount())!=0
                || !"REFUND_PENDING".equals(order.getPayment().getPgStatus())) {
            postpone(job,true);
            return;
        }
        String next = switch (result.status()) {
            case "processed" -> "COMPLETED";
            case "failed" -> "FAILED";
            default -> job.attempt()>=6?"MANUAL":"CHECKING";
        };
        if (db.update("""
                update refund_request set provider_id=?,state=?,due=? where order_id=? and attempts=? and state='CHECKING'
                """,result.id(),next,DeliveryQueue.retryAt(job.attempt()),job.id(),job.attempt())!=1) return;
        if ("COMPLETED".equals(next)) {
            order.getPayment().setPgStatus("REFUNDED");
            journal.emit(job.id(),OrderEvent.Kind.RefundCompleted);
        } else if ("FAILED".equals(next)) order.getPayment().setPgStatus("REFUND_FAILED");
    }
}
