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
    private final RefundPolicy policy;

    private record Job(long id,String payment,String receipt,BigDecimal amount,int attempt,String providerId) {}

    // Claim and commit the one-shot dispatch marker before doing any network I/O.
    private Job claim(long id) {
        var order = orders.findLockedByOrderId(id).orElseThrow();
        long now = System.currentTimeMillis();
        var rows = db.query("""
                select * from refund_request where order_id=? and state in ('REQUESTED','CHECKING')
                    and due<=? for update
                """,(rs,n) -> new Job(id,null,rs.getString("receipt"),rs.getBigDecimal("amount"),
                rs.getInt("attempts")+1,rs.getString("provider_id")),id,now);
        if (rows.isEmpty()) return null;
        Job row = rows.get(0);
        String payment = policy.verifiedPayment(order,row.amount());
        boolean valid = payment!=null && "CANCELLED".equals(order.getOrderStatus())
                && "REFUND_PENDING".equals(order.getPayment().getPgStatus())
                && row.receipt().matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")
                && row.attempt()>0 && row.attempt()<=6;
        if (valid && row.attempt()==1) {
            valid = row.providerId()==null && db.update("""
                    update capture_evidence set dispatched=true where order_id=? and dispatched=false
                    and exists (select 1 from refund_request where order_id=? and state='REQUESTED')
                    """,id,id)==1;
        } else if (valid) {
            valid = db.queryForObject("select dispatched from capture_evidence where order_id=?",Boolean.class,id);
        }
        if (!valid) {
            flagReview(order);
            db.update("update refund_request set state='MANUAL' where order_id=?",id);
            policy.audit(id,"REFUND_EVIDENCE_CONFLICT");
            return null;
        }
        db.update("update refund_request set state='CHECKING',due=?,attempts=? where order_id=?",
                now+60000,row.attempt(),id);
        policy.audit(id,row.attempt()==1 ? "DISPATCH_CLAIMED" : "RECEIPT_LOOKUP");
        return new Job(id,payment,row.receipt(),row.amount(),row.attempt(),row.providerId());
    }

    @Scheduled(fixedDelay=15000)
    public void process() {
        var ids = db.queryForList("""
                select order_id from refund_request where state in ('REQUESTED','CHECKING')
                and due<=? order by due limit 10
                """,Long.class,System.currentTimeMillis());
        for (long id : ids) {
            var job = tx.execute(status -> claim(id));
            if (job==null) continue;
            try {
                long amount = PaymentLinks.paise(job.amount());
                var refund = links.refund(job.payment(),job.receipt(),amount,job.attempt()==1);
                if (refund==null || refund.id()==null || !job.receipt().equals(refund.receipt()) || !job.payment().equals(refund.payment_id())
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

    private void flagReview(com.springBoot.ecommerce.model.Order order) {
        if ("REFUND_PENDING".equals(order.getPayment().getPgStatus()))
            order.getPayment().setPgStatus("REFUND_REVIEW");
    }

    private void postpone(Job job,boolean manual) {
        tx.executeWithoutResult(status -> {
            var order = orders.findLockedByOrderId(job.id()).orElseThrow();
            boolean review = manual || job.attempt()>=6;
            if (db.update("update refund_request set due=?,state=? where order_id=? and attempts=? and state='CHECKING'",
                    DeliveryQueue.retryAt(job.attempt()),review?"MANUAL":"CHECKING",job.id(),job.attempt())==1) {
                if (review) flagReview(order);
                policy.audit(job.id(),review ? "REFUND_REVIEW" : "RETRY_LOOKUP");
            }
        });
    }

    private void settle(Job job,PaymentLinks.Refund result) {
        var order = orders.findLockedByOrderId(job.id()).orElseThrow();
        if (!"CANCELLED".equals(order.getOrderStatus()) || !job.payment().equals(policy.verifiedPayment(order,job.amount()))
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
                and receipt=? and amount=?
                """,result.id(),next,DeliveryQueue.retryAt(job.attempt()),job.id(),job.attempt(),job.receipt(),job.amount())!=1) return;
        policy.audit(job.id(),"REFUND_"+next);
        if ("MANUAL".equals(next)) flagReview(order);
        if ("COMPLETED".equals(next)) {
            order.getPayment().setPgStatus("REFUNDED");
            journal.emit(job.id(),OrderEvent.Kind.RefundCompleted);
        } else if ("FAILED".equals(next)) order.getPayment().setPgStatus("REFUND_FAILED");
    }
}
