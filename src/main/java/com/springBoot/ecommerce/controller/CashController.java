package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.Repository.OrderRepository;
import com.springBoot.ecommerce.service.RefundPolicy;
import com.springBoot.ecommerce.util.AuthUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

/** Admin attestation of an existing physical receipt. Never initiates a transfer. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/orders/{id}/cash")
@Transactional(isolation=Isolation.READ_COMMITTED)
public class CashController {
    private final OrderRepository orders;
    private final AuthUtil auth;
    private final JdbcTemplate db;
    private final RefundPolicy policy;

    public record Evidence(@NotNull @Pattern(regexp="[A-Z0-9][A-Z0-9_-]{7,79}") String reference,
                           @NotNull @Positive @Digits(integer=36,fraction=2) BigDecimal amount) {}
    public record Entry(String kind,Long returnId,String reference,BigDecimal amount,long actorId,long recordedMs) {}

    @GetMapping
    public List<Entry> history(@PathVariable long id) {
        return db.query("select * from cod_evidence where order_id=? order by entry_id",
                (r,n)->new Entry(r.getString("entry_kind"),r.getObject("return_id",Long.class),
                        r.getString("evidence_ref"),r.getBigDecimal("amount"),r.getLong("actor_id"),r.getLong("recorded_ms")),id);
    }

    @PostMapping
    public Entry collect(@PathVariable long id,@RequestBody @Valid Evidence proof) {
        return record(id,null,proof);
    }

    @PostMapping("/refunds/{rid}")
    public Entry refund(@PathVariable long id,@PathVariable long rid,@RequestBody @Valid Evidence proof) {
        return record(id,rid,proof);
    }

    private Entry record(long id,Long rid,Evidence proof) {
        var order=orders.findLockedByOrderId(id).orElseThrow(()->new APIException("Order unavailable"));
        var payment=order.getPayment();
        if (!"DELIVERED".equals(order.getOrderStatus()) || !"COD".equals(payment.getPaymentMethod()))
            throw new APIException("Delivered COD required");
        var entries=history(id);
        String kind=rid==null?"COLLECTED":"REFUND";
        if (rid==null) {
            if (!entries.isEmpty() || !"DUE".equals(payment.getPgStatus()) || order.getTotalAmount().compareTo(proof.amount())!=0)
                throw new APIException("Collection unavailable or amount mismatch");
            payment.setPgStatus("PAID");
        } else {
            if (!"PAID".equals(payment.getPgStatus()) || entries.isEmpty()
                    || !"COLLECTED".equals(entries.get(0).kind()) || entries.get(0).amount().compareTo(order.getTotalAmount())!=0
                    || !policy.validReturns(order)
                    || db.update("""
                        update return_refund set state='COMPLETED' where return_id=? and amount=? and state='MANUAL'
                        and attempts=0 and provider_id is null and exists
                        (select 1 from merchandise_return where order_id=? and return_id=? and state='RECEIVED')
                        """,rid,proof.amount(),id,rid)!=1)
                throw new APIException("Refund unavailable or amount mismatch");
        }
        long actor=auth.loggedInUserId(),now=System.currentTimeMillis();
        db.update("""
                insert into cod_evidence(order_id,return_id,entry_kind,evidence_ref,amount,actor_id,recorded_ms,collection_order)
                values(?,?,?,?,?,?,?,?)
                """,id,rid,kind,proof.reference(),proof.amount(),actor,now,rid==null?id:null);
        policy.audit(id,"COD_"+kind);
        return new Entry(kind,rid,proof.reference(),proof.amount(),actor,now);
    }
}
