package com.springBoot.ecommerce.payload;

import java.math.BigDecimal;
import java.util.List;
public record OrderDTO(Long orderId, String orderStatus, BigDecimal totalAmount,
                       String deliveryAddress, List<OrderItemDTO> orderItems, PaymentDTO payment,
                       String couponCode, BigDecimal couponDiscount) {}
