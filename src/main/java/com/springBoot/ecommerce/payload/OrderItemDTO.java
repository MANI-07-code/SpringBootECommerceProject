package com.springBoot.ecommerce.payload;

import java.math.BigDecimal;
public record OrderItemDTO(Long productId, String name, int quantity, BigDecimal unitPrice) {}
