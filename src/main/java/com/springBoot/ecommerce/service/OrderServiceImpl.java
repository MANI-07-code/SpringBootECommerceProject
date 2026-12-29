package com.springBoot.ecommerce.service;

import com.springBoot.ecommerce.Exceptions.APIException;
import com.springBoot.ecommerce.Repository.*;
import com.springBoot.ecommerce.model.*;
import com.springBoot.ecommerce.payload.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import static com.springBoot.ecommerce.events.OrderEvent.Kind.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
@Transactional(isolation=Isolation.READ_COMMITTED)
public class OrderServiceImpl implements OrderService {
    private final CartRepository carts;
    private final AddressRepository addresses;
    private final UserRepository users;
    private final ProductRepository products;
    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final PaymentLinks links;
    private final com.springBoot.ecommerce.events.Journal journal;

    @com.springBoot.ecommerce.catalog.CatalogWrite
    public OrderDTO placeOrder(String email, String method, OrderRequestDTO request, String key) {
        method = method.toUpperCase(Locale.ROOT);
        if (!Set.of("COD","RAZORPAY").contains(method) || !key.matches("[A-Za-z0-9_-]{1,80}"))
            throw new APIException("Use COD or RAZORPAY and a valid Idempotency-Key");
        User user = users.findLockedByEmail(email).orElseThrow();
        Order previous = orders.findByEmailAndRequestKey(email,key).orElse(null);
        if (previous != null) {
            if (!previous.getOriginalAddressId().equals(request.addressId())
                    || !previous.getPayment().getPaymentMethod().equals(method))
                throw new APIException("Key already used for a different checkout");
            return view(previous);
        }
        Address a = addresses.findById(request.addressId())
                .filter(address -> address.getUser().getUserId().equals(user.getUserId()))
                .orElseThrow(() -> new APIException("Address unavailable"));
        Cart cart = carts.findCartByEmail(email);
        if (cart == null || cart.getCartItems().isEmpty()) throw new APIException("Cart is empty");

        Order order = new Order();
        order.setRequestKey(key);
        order.setEmail(email);
        order.setOriginalAddressId(a.getAddressId());
        order.setDeliveryAddress(String.join(", ",a.getBuilding(),a.getStreet(),a.getCity(),
                a.getState(),a.getCountry(),a.getPincode()));
        order.setOrderDate(LocalDate.now());
        order.setTotalAmount(BigDecimal.ZERO);
        // Every checkout locks products in the same order.
        cart.getCartItems().stream().sorted(Comparator.comparing(i -> i.getProduct().getProductId()))
                .forEach(item -> reserve(order,item));
        Payment payment = new Payment();
        payment.setPaymentMethod(method);
        if (method.equals("COD")) {
            order.setOrderStatus("CONFIRMED");
            payment.setPgStatus("DUE");
        } else {
            String reference = UUID.randomUUID().toString();
            var link = links.create(reference,order.getTotalAmount());
            check(link, reference, order);
            if (!"created".equals(link.status()) || link.amount_paid() != 0
                    || !validCheckoutUrl(link.short_url()))
                throw new APIException("Payment link unavailable");
            payment.setReferenceId(reference);
            payment.setLinkId(link.id());
            payment.setCheckoutUrl(link.short_url());
            payment.setPgStatus("PENDING");
            order.setOrderStatus("PAYMENT_PENDING");
        }
        order.setPayment(payments.save(payment));
        orders.save(order);
        journal.record(order,"user:"+user.getUserId(),OrderCreated);
        if (method.equals("COD")) journal.emit(order.getOrderId(),OrderConfirmed);
        cart.getCartItems().clear();
        cart.setTotalPrice(BigDecimal.ZERO);
        return view(order);
    }

    private void reserve(Order order, CartItem item) {
        Product p = products.findLockedByProductId(item.getProduct().getProductId()).orElseThrow();
        int count = item.getQuantity();
        if (count < 1 || count > p.getQuantity()) throw new APIException("Insufficient stock");
        p.setQuantity(p.getQuantity() - count);
        OrderItem line = new OrderItem();
        line.setOrder(order);
        line.setProduct(p);
        line.setProductName(p.getProductName());
        line.setOrderedProductPrice(p.getSpecialPrice());
        line.setDiscount(p.getDiscount());
        line.setQuantity(count);
        order.getOrderItems().add(line);
        order.setTotalAmount(order.getTotalAmount().add(p.getSpecialPrice().multiply(BigDecimal.valueOf(count))));
    }

    private boolean validCheckoutUrl(String value) {
        if (value == null || value.length() > 255) return false;
        try {
            var uri = java.net.URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private void check(PaymentLinks.Link link, String reference, Order order) {
        if (link == null || link.id() == null || !link.id().matches("plink_[A-Za-z0-9]+")
                || link.status() == null || !reference.equals(link.reference_id()) || !"INR".equals(link.currency())
                || link.amount() != PaymentLinks.paise(order.getTotalAmount()))
            throw new APIException("Payment details do not match");
    }

    public List<OrderDTO> history(String email) {
        return orders.findByEmailOrderByOrderIdDesc(email).stream().map(this::view).toList();
    }

    @com.springBoot.ecommerce.catalog.CatalogWrite
    public void webhook(String linkId) {
        Long id = orders.idByLink(linkId).orElseThrow(() -> new APIException("Unknown link"));
        reconcile(id,null);
    }

    @com.springBoot.ecommerce.catalog.CatalogWrite
    public OrderDTO refresh(String email, Long id) {
        return view(reconcile(id,email));
    }

    private Order reconcile(Long id, String email) {
        Order order = orders.findLockedByOrderId(id).filter(o -> email == null || o.getEmail().equals(email))
                .orElseThrow(() -> new APIException("Order unavailable"));
        if (!"PAYMENT_PENDING".equals(order.getOrderStatus())) return order;
        Payment pay = order.getPayment();
        var link = links.fetch(pay.getLinkId());
        check(link, pay.getReferenceId(), order);
        if (!pay.getLinkId().equals(link.id())) throw new APIException("Incorrect payment link");
        if ("paid".equals(link.status()) && link.amount_paid() == link.amount()) {
            order.setOrderStatus("CONFIRMED");
            pay.setPgStatus("PAID");
            journal.emit(id,PaymentCompleted);
            journal.record(order,"provider",OrderConfirmed);
        } else if (Set.of("expired","cancelled").contains(link.status()) && link.amount_paid() == 0) {
            order.getOrderItems().stream().sorted(Comparator.comparing(i -> i.getProduct().getProductId()))
                    .forEach(i -> {
                        Product p = products.findLockedByProductId(i.getProduct().getProductId()).orElseThrow();
                        p.setQuantity(Math.addExact(p.getQuantity(),i.getQuantity()));
                    });
            order.setOrderStatus("CANCELLED");
            journal.emit(id,PaymentFailed);
            journal.record(order,"provider",OrderCancelled);
            pay.setPgStatus(link.status().toUpperCase(Locale.ROOT));
        }
        return order;
    }

    private OrderDTO view(Order order) {
        Payment pay = order.getPayment();
        var summary = new PaymentDTO(pay.getPaymentMethod(),pay.getPgStatus(),pay.getLinkId(),
                "PENDING".equals(pay.getPgStatus()) ? pay.getCheckoutUrl() : null);
        var items = order.getOrderItems().stream().map(i -> new OrderItemDTO(i.getProduct().getProductId(),
                i.getProductName(),i.getQuantity(),i.getOrderedProductPrice())).toList();
        return new OrderDTO(order.getOrderId(),order.getOrderStatus(),order.getTotalAmount(),
                order.getDeliveryAddress(),items,summary);
    }
}
