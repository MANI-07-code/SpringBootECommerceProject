package com.springBoot.ecommerce.controller;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/reconciliation")
public class ReconciliationController {
    private final JdbcTemplate db;

    public record Review(long orderId, String orderStatus, String paymentStatus, String refundState,
                         boolean sellerReview, boolean missingCapture, String lastAction, String intentState,
                         long returnReviews, boolean cashDue) {}

    // WebSecurityConfig requires ADMIN. Do not expose customer details or provider identifiers.
    @GetMapping
    public List<Review> reviews(@RequestParam(defaultValue="0") long after) {
        return db.query("""
                select o.order_id,o.order_status,p.pg_status,r.state,
                    exists(select 1 from order_items i where i.order_id=o.order_id and i.seller_verified=false),
                    (p.payment_method='RAZORPAY' and e.order_id is null),
                    (select a.action_code from reconciliation_audit a where a.order_id=o.order_id
                       order by a.seq desc limit 1), pi.state,coalesce(rr.cases_pending,0),
                    (p.payment_method='COD' and p.pg_status='DUE' and o.order_status='DELIVERED')
                from orders o join payments p on o.payment_id=p.payment_id
                left join (select m.order_id,count(*) cases_pending from merchandise_return m
                    join return_refund f on f.return_id=m.return_id where f.state in ('MANUAL','FAILED')
                    group by m.order_id) rr on rr.order_id=o.order_id
                left join payment_intent pi on pi.order_id=o.order_id
                left join refund_request r on o.order_id=r.order_id
                left join capture_evidence e on o.order_id=e.order_id
                where o.order_id>? and (pi.state='MANUAL' or r.state in ('MANUAL','FAILED')
                    or rr.cases_pending>0 or (p.payment_method='COD' and p.pg_status='DUE' and o.order_status='DELIVERED')
                    or (p.pg_status in ('REFUND_PENDING','REFUND_REVIEW') and r.order_id is null)
                    or (p.payment_method='RAZORPAY' and e.order_id is null and p.pg_status in ('PAID','REFUND_PENDING','REFUND_REVIEW'))
                    or (o.order_status in ('CONFIRMED','PROCESSING','SHIPPED','OUT_FOR_DELIVERY') and exists
                        (select 1 from order_items i where i.order_id=o.order_id and i.seller_verified=false)))
                order by o.order_id limit 50
                """,(rs,n)->new Review(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),
                    rs.getBoolean(5),rs.getBoolean(6),rs.getString(7),rs.getString(8),rs.getLong(9),rs.getBoolean(10)),after);
    }
}
