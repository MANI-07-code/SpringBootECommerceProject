package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.service.*;
import com.springBoot.ecommerce.payload.OrderDTO;
import com.springBoot.ecommerce.util.AuthUtil;
import lombok.RequiredArgsConstructor;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/orders/{id}")
public class FulfilmentController {
    private final OrderLifecycle lifecycle;
    private final OrderTransactions tx;
    private final AuthUtil auth;
    private final PaymentLinks links;

    @GetMapping
    public OrderDTO details(@PathVariable long id) {
        return tx.lookup(id,auth.loggedInEmail()).order();
    }

    @PostMapping("/status/{target}")
    public String advance(@PathVariable long id,@PathVariable String target) {
        return lifecycle.advance(id,target);
    }

    @PostMapping("/cancel")
    public OrderDTO cancel(@PathVariable long id) {
        var current = tx.lookup(id,auth.loggedInEmail()).order();
        if (!"PAYMENT_PENDING".equals(current.orderStatus())) return lifecycle.cancelConfirmed(id);
        if (current.payment().linkId()==null)
            throw new com.springBoot.ecommerce.Exceptions.APIException("Refresh unresolved payment first");
        return tx.apply(id,links.cancel(current.payment().linkId()),false);
    }

    @GetMapping("/shipment")
    public OrderLifecycle.Shipment shipment(@PathVariable long id) { return lifecycle.shipment(id); }

    @GetMapping("/history")
    public List<Map<String,Object>> timeline(@PathVariable long id) { return lifecycle.timeline(id); }
}
