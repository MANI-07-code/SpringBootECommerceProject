package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.model.Order;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** An old reference or an order marked PAID alone cannot authorize a refund. */
@Service
@RequiredArgsConstructor
public class RefundPolicy {
    private final JdbcTemplate db;

    public void audit(long orderId, String code) {
        db.update("insert into reconciliation_audit(order_id,action_code) values(?,?)",orderId,code);
    }

    // Called only after the provider link, reference, currency and full amount were checked.
    public void recordCapture(Order order, PaymentLinks.Link link) {
        var pay = order.getPayment();
        String payment = link.paymentId();
        if (payment == null || !payment.matches("pay_[A-Za-z0-9]+")
                || link.reference_id().isBlank() || !"RAZORPAY".equals(pay.getPaymentMethod())) {
            audit(order.getOrderId(),"CAPTURE_UNVERIFIED");
            return;
        }
        int updated = db.update("""
                update payment_intent set provider_payment=?
                where order_id=? and reference_id=? and amount=? and provider_payment is null
                and state='WAITING'
                """,payment,order.getOrderId(),pay.getReferenceId(),order.getTotalAmount());
        if (updated != 1) {
            audit(order.getOrderId(),"INTENT_NOT_VERIFIED");
            return;
        }
        db.update("""
                insert into capture_evidence(order_id,payment_id,reference_id,link_id,provider_payment,amount)
                values(?,?,?,?,?,?)
                """,order.getOrderId(),pay.getPaymentId(),pay.getReferenceId(),pay.getLinkId(),payment,order.getTotalAmount());
    }

    // At receipt, cumulative rounding can shift one cent between adjacent allocations.
    public boolean validReturns(Order order) {
        var subtotal=order.getTotalAmount().add(order.getCouponDiscount());
        if (subtotal.signum()<=0 || order.getCouponDiscount().signum()<0) return false;
        record Line(long product,int units,BigDecimal amount) {}
        var rows=db.query("""
                select r.product_id,r.units,f.amount from merchandise_return r left join return_refund f on f.return_id=r.return_id
                where r.order_id=? and r.state='RECEIVED'
                """,(r,n)->new Line(r.getLong(1),r.getInt(2),r.getBigDecimal(3)),order.getOrderId());
        var counts=new java.util.HashMap<Long,Long>();
        BigDecimal gross=BigDecimal.ZERO,allocated=BigDecimal.ZERO;
        for (var row:rows) {
            var item=order.getOrderItems().stream().filter(i->i.getProduct().getProductId()==row.product()).findFirst().orElse(null);
            if (item==null || row.units()<1 || row.amount()==null || row.amount().signum()<0
                    || counts.merge(row.product(),(long)row.units(),Long::sum)>item.getQuantity()) return false;
            var line=item.getOrderedProductPrice().multiply(BigDecimal.valueOf(row.units()));
            var share=line.multiply(order.getTotalAmount());
            if (row.amount().compareTo(share.divide(subtotal,2,java.math.RoundingMode.FLOOR))<0
                    || row.amount().compareTo(share.divide(subtotal,2,java.math.RoundingMode.CEILING))>0) return false;
            gross=gross.add(line);
            allocated=allocated.add(row.amount());
        }
        return gross.compareTo(subtotal)<=0 && allocated.compareTo(gross.multiply(order.getTotalAmount())
                .divide(subtotal,2,java.math.RoundingMode.HALF_UP))==0;
    }

    public String verifiedPayment(Order order, BigDecimal amount) {
        var pay = order.getPayment();
        if (!"RAZORPAY".equals(pay.getPaymentMethod()) || amount.signum() <= 0
                || order.getTotalAmount().compareTo(amount)!=0) return null;
        var matches = db.query("""
                select e.*, i.reference_id as intent_ref, i.provider_payment as intent_capture
                from capture_evidence e join payment_intent i on i.order_id=e.order_id
                where e.order_id=? and e.payment_id=? and e.amount=? and i.amount=e.amount and i.state='CLOSED'
                """,(rs,row) -> {
            String id = rs.getString("provider_payment");
            String ref = rs.getString("reference_id");
            String link = rs.getString("link_id");
            // Case-sensitive comparison even when MySQL uses a case-insensitive collation.
            return id.matches("pay_[A-Za-z0-9]+") && id.equals(rs.getString("intent_capture"))
                    && !ref.isBlank() && ref.equals(rs.getString("intent_ref")) && ref.equals(pay.getReferenceId())
                    && link.matches("plink_[A-Za-z0-9]+") && link.equals(pay.getLinkId()) ? id : null;
        },order.getOrderId(),pay.getPaymentId(),amount);
        return matches.size()==1 ? matches.get(0) : null;
    }
}
