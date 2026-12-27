package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.Repository.*;
import com.springBoot.ecommerce.model.*;
import com.springBoot.ecommerce.payload.*;
import com.springBoot.ecommerce.util.AuthUtil;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
@RequiredArgsConstructor
public class CartServiceImpl implements CartService {
    private final CartRepository carts;
    private final UserRepository users;
    private final ProductRepository products;
    private final AuthUtil auth;
    private final ModelMapper mapper;

    private Cart mine(boolean create) {
        String email = auth.loggedInEmail();
        User user = users.findLockedByEmail(email).orElseThrow();
        Cart cart = carts.findCartByEmail(email);
        if (cart != null) return cart;
        if (!create) throw new APIException("Cart missing");
        cart = new Cart();
        cart.setUser(user);
        return carts.save(cart);
    }

    private CartItem line(Cart cart, Long productId) {
        return cart.getCartItems().stream()
                .filter(i -> i.getProduct().getProductId().equals(productId))
                .findFirst().orElseThrow(() -> new APIException("Item missing"));
    }

    public CartDTO addProductToCart(Long productId, Integer quantity) {
        Cart cart = mine(true);
        Product product = products.findById(productId).orElseThrow(() -> new APIException("Product missing"));
        if (quantity <= 0 || quantity > product.getQuantity()) throw new APIException("Invalid quantity");
        if (cart.getCartItems().stream().anyMatch(i -> i.getProduct().getProductId().equals(productId)))
            throw new APIException("Use the quantity endpoint for an existing item");
        CartItem item = new CartItem();
        item.setCart(cart);
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setDiscount(product.getDiscount());
        item.setProductPrice(product.getSpecialPrice());
        cart.getCartItems().add(item);
        return changed(cart);
    }

    public CartDTO updateProductQuantityInCart(Long productId, Integer delta) {
        Cart cart = mine(false);
        CartItem item = line(cart, productId);
        long next = (long) item.getQuantity() + delta;
        if (next < 0 || (delta > 0 && next > item.getProduct().getQuantity()))
            throw new APIException("Insufficient stock");
        if (next == 0) cart.getCartItems().removeIf(i -> i == item);
        else item.setQuantity((int) next);
        return changed(cart);
    }

    public String deleteProductFromCart(Long cartId, Long productId) {
        Cart cart = mine(false);
        if (!cart.getCartId().equals(cartId)) throw new APIException("Cart missing");
        CartItem item = line(cart, productId);
        cart.getCartItems().removeIf(i -> i == item);
        changed(cart);
        return "Removed";
    }

    private CartDTO changed(Cart cart) {
        CartDTO result = view(cart);
        cart.setTotalPrice(result.getTotalPrice());
        return result;
    }

    private CartDTO view(Cart cart) {
        CartDTO result = new CartDTO();
        result.setCartId(cart.getCartId());
        BigDecimal total = BigDecimal.ZERO;
        for (CartItem item : cart.getCartItems()) {
            ProductDTO dto = mapper.map(item.getProduct(), ProductDTO.class);
            dto.setQuantity(item.getQuantity());
            result.getProducts().add(dto);
            total = total.add(dto.getSpecialPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        result.setTotalPrice(total);
        return result;
    }

    public CartDTO getCart(String email, Long cartId) {
        Cart cart = carts.findCartByEmailAndCartId(email, cartId);
        if (cart == null) throw new APIException("Cart missing");
        return view(cart);
    }

    public List<CartDTO> getAllCarts() {
        return carts.findAll().stream().map(this::view).toList();
    }
}
