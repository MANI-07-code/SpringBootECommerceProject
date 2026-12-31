package com.springBoot.ecommerce.payload;

import jakarta.validation.constraints.*;
public record OrderRequestDTO(@NotNull @Positive Long addressId,
                              @Pattern(regexp="[A-Z0-9_-]{1,32}") String couponCode) {
    public OrderRequestDTO(Long addressId) { this(addressId,null); }
}
