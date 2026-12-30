package com.springBoot.ecommerce.payload;

import jakarta.validation.constraints.*;
public record OrderRequestDTO(@NotNull @Positive Long addressId) {}
