package com.springBoot.ecommerce.events;

import java.util.UUID;

public record OrderEvent(int version, UUID eventId, long orderId, Kind type, long occurred) {
    public enum Kind {
        OrderCreated, OrderConfirmed, PaymentCompleted, PaymentFailed, OrderCancelled,
        OrderProcessing, OrderShipped, OrderOutForDelivery, OrderDelivered, RefundCompleted
    }
    public OrderEvent {
        if (version != 1 || eventId == null || orderId < 1 || type == null || occurred < 1)
            throw new IllegalArgumentException("Invalid order event");
    }
}
