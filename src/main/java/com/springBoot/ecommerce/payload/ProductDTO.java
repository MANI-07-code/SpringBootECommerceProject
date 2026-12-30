package com.springBoot.ecommerce.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductDTO {
    private Long productId;
    @jakarta.validation.constraints.NotBlank
    @jakarta.validation.constraints.Size(min=3,max=255)
    private String productName;
    private String image;
    @jakarta.validation.constraints.NotBlank
    @jakarta.validation.constraints.Size(min=3,max=255)
    private String description;
    private Integer quantity;
    private java.math.BigDecimal price;
    private java.math.BigDecimal discount;
    private java.math.BigDecimal specialPrice;
}
