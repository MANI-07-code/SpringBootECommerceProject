package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.model.Order;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class Coupons {
    private final JdbcTemplate db;
    public record Offer(@NotNull @Pattern(regexp="[A-Z0-9_-]{1,32}") String code,
                        @NotNull @Pattern(regexp="FIXED|PERCENT") String kind,
                        @NotNull @Positive @Digits(integer=16,fraction=2) BigDecimal amount,
                        @NotNull @PositiveOrZero @Digits(integer=16,fraction=2) BigDecimal minimum,
                        @NotNull @Positive @Digits(integer=16,fraction=2) BigDecimal cap,
                        @NotNull @Future Instant expires, @Positive int globalLimit, @Positive int customerLimit) {}
    public record Listing(Offer offer, boolean active) {}

    @Transactional
    public void create(Offer o) {
        if (o.kind().equals("PERCENT") && o.amount().compareTo(BigDecimal.valueOf(100))>0)
            throw new APIException("Percentage exceeds 100");
        db.update("""
                insert into coupon(code,kind,magnitude,minimum_total,ceiling_amount,expires_ms,global_limit,customer_limit)
                values(?,?,?,?,?,?,?,?)
                """,o.code(),o.kind(),o.amount(),o.minimum(),o.cap(),o.expires().toEpochMilli(),o.globalLimit(),o.customerLimit());
    }

    public void toggle(String code,boolean active) {
        if (db.update("update coupon set active=? where code=?",active,code)!=1) throw new APIException("Coupon unavailable");
    }

    private Listing read(java.sql.ResultSet r,int row) throws java.sql.SQLException {
        return new Listing(new Offer(r.getString("code"),r.getString("kind"),r.getBigDecimal("magnitude"),
                r.getBigDecimal("minimum_total"),r.getBigDecimal("ceiling_amount"),Instant.ofEpochMilli(r.getLong("expires_ms")),
                r.getInt("global_limit"),r.getInt("customer_limit")),r.getBoolean("active"));
    }

    public List<Listing> list(String after) {
        return db.query("select * from coupon where code>? order by code limit 50",this::read,after);
    }

    // Called inside READ_COMMITTED checkout. Hold the coupon lock until the order is persisted.
    public void redeem(Order order,String code) {
        if (code==null) return;
        Offer o=db.query("select * from coupon where code=? and active=true for update",this::read,code)
                .stream().findFirst().orElseThrow(()->new APIException("Coupon unavailable")).offer();
        BigDecimal total=order.getTotalAmount();
        String usage="select count(*) from orders where coupon_code=? and order_status<>'CANCELLED'";
        if (!Instant.now().isBefore(o.expires()) || total.compareTo(o.minimum())<0
                || db.queryForObject(usage,Long.class,code)>=o.globalLimit()
                || db.queryForObject(usage+" and email=?",Long.class,code,order.getEmail())>=o.customerLimit())
            throw new APIException("Coupon unavailable");
        BigDecimal discount=(o.kind().equals("PERCENT") ? total.multiply(o.amount()).movePointLeft(2) : o.amount())
                .min(o.cap()).setScale(2,RoundingMode.HALF_UP);
        if (discount.signum()<=0 || discount.compareTo(total)>=0)
            throw new APIException("Coupon requires a positive discount and balance");
        order.setCouponCode(code);
        order.setCouponDiscount(discount);
        order.setTotalAmount(total.subtract(discount));
    }
}
