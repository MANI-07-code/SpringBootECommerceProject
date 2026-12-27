package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.payload.*;
import java.util.List;

public interface OrderService {
    OrderDTO placeOrder(String email, String method, OrderRequestDTO request, String key);
    List<OrderDTO> history(String email);
    OrderDTO refresh(String email, Long id);
    void webhook(String linkId);
}
