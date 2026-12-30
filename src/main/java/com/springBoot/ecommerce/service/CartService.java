package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.payload.CartDTO;

import java.util.List;

public interface CartService {
    CartDTO addProductToCart(Long productId,Integer quantity);

    List<CartDTO> getAllCarts();

    CartDTO getCart(String emailId, Long cartId);

    CartDTO updateProductQuantityInCart(Long productId, Integer delete);

    String deleteProductFromCart(Long cartId, Long productId);

}
