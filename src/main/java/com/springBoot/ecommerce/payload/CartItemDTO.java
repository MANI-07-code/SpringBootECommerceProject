package com.springBoot.ecommerce.payload;

public class CartItemDTO {
    private Long cartItemId;
    private CartDTO cart;
    private ProductDTO productDTO;
    private Integer quantity;
    private java.math.BigDecimal discount;
    private java.math.BigDecimal productPrice;
}
