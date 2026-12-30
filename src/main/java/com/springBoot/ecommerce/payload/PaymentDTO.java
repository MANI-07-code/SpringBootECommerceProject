package com.springBoot.ecommerce.payload;

public record PaymentDTO(String method, String status, String linkId, String checkoutUrl) {}
