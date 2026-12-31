package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.payload.*;
import com.springBoot.ecommerce.service.*;
import com.springBoot.ecommerce.util.AuthUtil;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orders;
    private final AuthUtil auth;
    private final PaymentLinks links;
    private final io.micrometer.core.instrument.MeterRegistry metrics;

    @PostMapping("/order/users/payments/{paymentMethod}")
    public OrderDTO orderProduct(@PathVariable String paymentMethod, @Valid @RequestBody OrderRequestDTO request,
                                 @RequestHeader("Idempotency-Key") String key) {
        String outcome="failure";
        try {
            var result=orders.placeOrder(auth.loggedInEmail(),paymentMethod,request,key);
            outcome="success";
            return result;
        } finally {
            metrics.counter("shop.checkout.requests","outcome",outcome).increment();
        }
    }

    @GetMapping("/orders")
    public List<OrderDTO> history() {
        return orders.history(auth.loggedInEmail());
    }

    @PostMapping("/orders/{id}/refresh")
    public OrderDTO refresh(@PathVariable Long id) {
        return orders.refresh(auth.loggedInEmail(),id);
    }

    @PostMapping("/payments/webhook")
    public void webhook(@RequestHeader("X-Razorpay-Signature") String signature, @RequestBody byte[] body) {
        orders.webhook(links.verifiedLinkId(body,signature));
    }
}
