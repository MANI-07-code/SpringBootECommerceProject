package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.Repository.*;
import com.springBoot.ecommerce.model.*;
import com.springBoot.ecommerce.util.AuthUtil;
import jakarta.validation.constraints.*;
import java.math.*;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
@RequiredArgsConstructor
public class Returns {
    private final AuthUtil auth;
    private final OrderRepository orders;
    private final ProductRepository products;
    private final JdbcTemplate db;
    private final RefundPolicy policy;
    @Value("${shop.return-days:14}") private int days;

    public record Request(@Positive long productId,@Positive int units,@NotBlank @Size(max=500) String reason) {}
    public record Case(long id,long productId,int units,String reason,String state,boolean restocked,
                       BigDecimal amount,String refund) {}
    private static final String SELECT="""
            select r.*,f.amount,f.state refund_status from merchandise_return r
            left join return_refund f on f.return_id=r.return_id where r.order_id=?
            """;
    private Case read(java.sql.ResultSet r,int n) throws java.sql.SQLException {
        return new Case(r.getLong("return_id"),r.getLong("product_id"),r.getInt("units"),r.getString("reason"),
                r.getString("state"),r.getBoolean("restocked"),r.getBigDecimal("amount"),r.getString("refund_status"));
    }

    private Order order(long id,boolean admin) {
        var order=orders.findLockedByOrderId(id).orElseThrow(()->new APIException("Order unavailable"));
        if (!admin && !auth.loggedInEmail().equals(order.getEmail())) throw new APIException("Order unavailable");
        if (!"DELIVERED".equals(order.getOrderStatus())) throw new APIException("Delivery required");
        return order;
    }
    private Case get(long order,long id) {
        return db.query(SELECT+" and r.return_id=?",this::read,order,id).stream().findFirst()
                .orElseThrow(()->new APIException("Return unavailable"));
    }
    private OrderItem item(Order order,long product) {
        return order.getOrderItems().stream().filter(i->i.getProduct().getProductId()==product).findFirst()
                .orElseThrow(()->new APIException("Item unavailable"));
    }
    public List<Case> list(long id,boolean admin) {
        order(id,admin);
        return db.query(SELECT+" order by r.return_id",this::read,id);
    }

    public Case request(long id,String key,Request input) {
        var order=order(id,false);
        if (!key.matches("[a-zA-Z0-9_-]{1,80}")) throw new APIException("Invalid key");
        var previous=db.query(SELECT+" and r.request_key=?",this::read,id,key);
        if (!previous.isEmpty()) {
            var row=previous.get(0);
            if (!input.equals(new Request(row.productId(),row.units(),row.reason()))) throw new APIException("Key already used");
            return row;
        }
        Long delivered=db.queryForObject("select max(occurred) from order_history where order_id=? and status='DELIVERED'",Long.class,id);
        if (delivered==null || System.currentTimeMillis()-delivered>Duration.ofDays(days).toMillis())
            throw new APIException("Outside return window");
        var line=item(order,input.productId());
        long reserved=db.queryForObject("""
                select coalesce(sum(units),0) from merchandise_return where order_id=? and product_id=? and state<>'REJECTED'
                """,Long.class,id,input.productId());
        if (input.units()<=0 || reserved+input.units()>line.getQuantity()) throw new APIException("Return exceeds purchase");
        db.update("""
                insert into merchandise_return(order_id,product_id,units,request_key,reason,state,created_ms)
                values(?,?,?,?,?,'REQUESTED',?)
                """,id,input.productId(),input.units(),key,input.reason(),System.currentTimeMillis());
        return db.queryForObject(SELECT+" and r.request_key=?",this::read,id,key);
    }

    @com.springBoot.ecommerce.catalog.CatalogWrite
    public Case decide(long id,long rid,String target,boolean restock) {
        var order=order(id,true);
        Case row=get(id,rid);
        if (target.equals(row.state())) return row;
        if (row.state().equals("REQUESTED") && Set.of("APPROVED","REJECTED").contains(target)) {
            db.update("update merchandise_return set state=? where return_id=?",target,rid);
        } else if (row.state().equals("APPROVED") && "RECEIVED".equals(target)) {
            if (restock) {
                Product product=products.findLockedByProductId(row.productId()).orElseThrow();
                product.setQuantity(Math.addExact(product.getQuantity(),row.units()));
            }
            db.update("update merchandise_return set state='RECEIVED',restocked=? where return_id=?",restock,rid);
            initiate(order,rid);
        } else throw new APIException("Invalid return transition");
        return get(id,rid);
    }

    private void initiate(Order order,long rid) {
        long id=order.getOrderId();
        var subtotal=order.getTotalAmount().add(order.getCouponDiscount());
        BigDecimal gross=BigDecimal.ZERO,issued=BigDecimal.ZERO;
        for (Case row:db.query(SELECT+" and r.state='RECEIVED'",this::read,id)) {
            gross=gross.add(item(order,row.productId()).getOrderedProductPrice().multiply(BigDecimal.valueOf(row.units())));
            if (row.amount()!=null) issued=issued.add(row.amount());
        }
        // Round the cumulative entitlement once so the last unit absorbs any rounding remainder.
        if (subtotal.signum()<=0 || gross.compareTo(subtotal)>0) throw new APIException("Check purchase totals");
        var amount=gross.multiply(order.getTotalAmount()).divide(subtotal,2,RoundingMode.HALF_UP).subtract(issued);
        boolean verified="PAID".equals(order.getPayment().getPgStatus()) && policy.verifiedPayment(order,order.getTotalAmount())!=null;
        String status=amount.signum()==0?"NO_BALANCE":verified?"REQUESTED":"MANUAL";
        db.update("insert into return_refund(return_id,receipt,amount,state) values(?,?,?,?)",rid,UUID.randomUUID().toString(),amount,status);
        if (!policy.validReturns(order)) throw new APIException("Return allocation mismatch");
        policy.audit(id,"RETURN_"+status);
    }
}
