package com.springBoot.ecommerce.controller;

import com.springBoot.ecommerce.Repository.CartRepository;
import com.springBoot.ecommerce.model.Cart;
import com.springBoot.ecommerce.payload.CartDTO;
import com.springBoot.ecommerce.service.CartService;
import com.springBoot.ecommerce.util.AuthUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class CartController {

    @Autowired
    AuthUtil authUtil;
    @Autowired
    CartRepository cartRepository;

    @Autowired
    CartService cartService;

    @PostMapping("carts/products/{productId}/quantity/{quantity}")
    public ResponseEntity<CartDTO> addProductToCart(@PathVariable Long productId,
                                                    @PathVariable Integer quantity){
        CartDTO cartDTO = cartService.addProductToCart(productId,quantity);

        return new ResponseEntity<>(cartDTO, HttpStatus.CREATED);
    }

    @GetMapping("/carts")
    public ResponseEntity<List<CartDTO>> getCarts(){
       List<CartDTO> cartDTOS =  cartService.getAllCarts();

       return  new ResponseEntity<>(cartDTOS,HttpStatus.OK);
    }

    @GetMapping("/carts/users/cart")
    public ResponseEntity<CartDTO> getCartById(){
        String emailId = authUtil.loggedInEmail();
        Cart cart = cartRepository.findCartByEmail(emailId);
        if (cart == null) return ResponseEntity.ok(new CartDTO());
        CartDTO cartDTO = cartService.getCart(emailId,cart.getCartId());
        return  new ResponseEntity<>(cartDTO,HttpStatus.OK);
    }

    @PutMapping("/cart/products/{productId}/quantity/{operation}")
    public ResponseEntity<CartDTO> updateCartProduct(@PathVariable Long productId,
                                                     @PathVariable String operation){
        if (!operation.equalsIgnoreCase("add") && !operation.equalsIgnoreCase("delete"))
            throw new com.springBoot.ecommerce.Exceptions.APIException("Use add or delete");
        CartDTO cartDTO = cartService.updateProductQuantityInCart(productId,
                operation.equalsIgnoreCase("delete")? -1:1);
        return  new ResponseEntity<>(cartDTO,HttpStatus.OK);
    }

    @DeleteMapping("/carts/{cartId}/product/{productId}")
    public ResponseEntity<String> deleteProductFromCart(@PathVariable Long cartId,
                                                        @PathVariable Long productId){
        String status = cartService.deleteProductFromCart(cartId,productId);

        return  new ResponseEntity<>(status,HttpStatus.OK);
    }
}
