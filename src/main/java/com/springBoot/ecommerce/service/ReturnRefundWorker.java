package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Repository.OrderRepository;
import com.springBoot.ecommerce.events.*;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class ReturnRefundWorker {
    private final JdbcTemplate db;
    private final OrderRepository orders;
    private final RefundPolicy policy;
    private final TransactionTemplate tx;
    private final PaymentLinks links;
    private final Journal journal;

    private record Job(long id,long order,String receipt,BigDecimal amount,int attempt,String provider,String payment) {}

    private Job claim(long id,long orderId) {
        var order=orders.findLockedByOrderId(orderId).orElseThrow();
        String payment=policy.verifiedPayment(order,order.getTotalAmount());
        var rows=db.query("""
                select f.* from return_refund f join merchandise_return r on r.return_id=f.return_id
                where f.return_id=? and r.order_id=? and r.state='RECEIVED' and f.due<=?
                and f.state in ('REQUESTED','CHECKING') for update
                """,(r,n)->new Job(id,orderId,r.getString("receipt"),r.getBigDecimal("amount"),r.getInt("attempts")+1,
                r.getString("provider_id"),payment),id,orderId,System.currentTimeMillis());
        if (rows.isEmpty()) return null;
        var job=rows.get(0);
        var total=db.queryForObject("""
                select sum(f.amount) from return_refund f join merchandise_return r on r.return_id=f.return_id where r.order_id=?
                """,BigDecimal.class,orderId);
        if (!"DELIVERED".equals(order.getOrderStatus()) || !"PAID".equals(order.getPayment().getPgStatus())
                || payment==null || !policy.validReturns(order) || job.attempt()>6 || job.amount().signum()<=0 || total.compareTo(order.getTotalAmount())>0
                || db.queryForObject("select count(*) from refund_request where order_id=?",Integer.class,orderId)>0
                || db.update("""
                    update return_refund set attempts=?,state='CHECKING',due=? where return_id=? and
                    ((state='REQUESTED' and attempts=0 and provider_id is null) or (state='CHECKING' and attempts>0))
                    """,job.attempt(),System.currentTimeMillis()+60000,id)!=1) {
            db.update("update return_refund set state='MANUAL' where return_id=?",id);
            policy.audit(orderId,"RETURN_REVIEW");
            return null;
        }
        return job;
    }

    @Scheduled(fixedDelay=15000)
    public void process() {
        var ids=db.query("""
                select f.return_id,r.order_id from return_refund f join merchandise_return r on r.return_id=f.return_id
                where f.state in ('REQUESTED','CHECKING') and f.due<=? order by f.due limit 10
                """,(r,n)->new long[]{r.getLong(1),r.getLong(2)},System.currentTimeMillis());
        for (var idsForJob:ids) {
            Job job=tx.execute(s->claim(idsForJob[0],idsForJob[1]));
            if (job==null) continue;
            try {
                long amount=PaymentLinks.paise(job.amount());
                var result=links.refund(job.payment(),job.receipt(),amount,job.attempt()==1);
                if (result==null || result.id()==null || !result.id().matches("rfnd_[A-Za-z0-9]+")
                        || !job.receipt().equals(result.receipt()) || !job.payment().equals(result.payment_id())
                        || !"INR".equals(result.currency()) || amount!=result.amount()
                        || job.provider()!=null && !job.provider().equals(result.id())) {
                    finish(job,"MANUAL",job.provider());
                } else finish(job,switch(result.status()) {
                    case "processed" -> "COMPLETED";
                    case "failed" -> "FAILED";
                    default -> "CHECKING";
                },result.id());
            } catch (RuntimeException uncertain) {
                finish(job,"CHECKING",job.provider());
            }
        }
    }

    private void finish(Job job,String state,String provider) {
        tx.executeWithoutResult(s->{
            var order=orders.findLockedByOrderId(job.order()).orElseThrow();
            boolean valid="DELIVERED".equals(order.getOrderStatus()) && "PAID".equals(order.getPayment().getPgStatus())
                    && job.payment().equals(policy.verifiedPayment(order,order.getTotalAmount()))
                    && policy.validReturns(order);
            String next=!valid || (job.attempt()>=6 && "CHECKING".equals(state))?"MANUAL":state;
            if (db.update("""
                    update return_refund set state=?,provider_id=?,due=? where return_id=? and attempts=?
                    and receipt=? and amount=? and state='CHECKING'
                    """,next,provider,DeliveryQueue.retryAt(job.attempt()),job.id(),job.attempt(),job.receipt(),job.amount())==1) {
                policy.audit(job.order(),"RETURN_"+next);
                if ("COMPLETED".equals(next)) journal.emit(job.order(),OrderEvent.Kind.RefundCompleted);
            }
        });
    }
}
