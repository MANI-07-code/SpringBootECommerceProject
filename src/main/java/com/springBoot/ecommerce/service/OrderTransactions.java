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
public class OrderTransactions {
    private final CartRepository carts;
    private final AddressRepository addresses;
    private final UserRepository users;
    private final ProductRepository products;
    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final RefundPolicy refundPolicy;
    private final Coupons coupons;
    private final org.springframework.jdbc.core.JdbcTemplate db;
    public record Reservation(OrderDTO order,String createReference) {}
    public record Lookup(OrderDTO order,String reference) {}
    private final com.springBoot.ecommerce.events.Journal journal;

    @com.springBoot.ecommerce.catalog.CatalogWrite
    public Reservation reserveCheckout(String email, String method, OrderRequestDTO request, String key) {
        method = method.toUpperCase(Locale.ROOT);
        if (!Set.of("COD","RAZORPAY").contains(method) || !key.matches("[A-Za-z0-9_-]{1,80}"))
            throw new APIException("Use COD or RAZORPAY and a valid Idempotency-Key");
        User user = users.findLockedByEmail(email).orElseThrow();
        Order previous = orders.findByEmailAndRequestKey(email,key).orElse(null);
        if (previous != null) {
            if (!previous.getOriginalAddressId().equals(request.addressId())
                    || !Objects.equals(previous.getCouponCode(),request.couponCode())
                    || !previous.getPayment().getPaymentMethod().equals(method))
                throw new APIException("Key already used for a different checkout");
            if ("FAILED".equals(previous.getPayment().getPgStatus())) throw new APIException("Use a new checkout key");
            return new Reservation(view(previous),null);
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
        coupons.redeem(order,request.couponCode());
        Payment payment = new Payment();
        payment.setPaymentMethod(method);
        if (method.equals("COD")) {
            order.setOrderStatus("CONFIRMED");
            payment.setPgStatus("DUE");
        } else {
            String reference = UUID.randomUUID().toString();
            payment.setReferenceId(reference);
            payment.setPgStatus("PENDING");
            order.setOrderStatus("PAYMENT_PENDING");
        }
        order.setPayment(payments.save(payment));
        orders.save(order);
        if (payment.getReferenceId()!=null)
            db.update("insert into payment_intent(order_id,reference_id,amount,state,attempts,due) values(?,?,?,'WAITING',0,?)",
                    order.getOrderId(),payment.getReferenceId(),order.getTotalAmount(),System.currentTimeMillis()+30000);
        journal.record(order,"user:"+user.getUserId(),OrderCreated);
        if (method.equals("COD")) journal.emit(order.getOrderId(),OrderConfirmed);
        cart.getCartItems().clear();
        cart.setTotalPrice(BigDecimal.ZERO);
        return new Reservation(view(order),payment.getReferenceId());
    }

    private void reserve(Order order, CartItem item) {
        Product p = products.findLockedByProductId(item.getProduct().getProductId()).orElseThrow();
        int count = item.getQuantity();
        if (count < 1 || count > p.getQuantity()) throw new APIException("Insufficient stock");
        p.setQuantity(p.getQuantity() - count);
        OrderItem line = new OrderItem();
        line.setOrder(order);
        line.setProduct(p);
        line.setSellerSnapshot(p.getUser()==null ? null : p.getUser().getUserId());
        line.setSellerVerified(line.getSellerSnapshot()!=null);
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
                || link.status() == null || reference == null || reference.isBlank() || !reference.equals(link.reference_id()) || !"INR".equals(link.currency())
                || link.amount() != PaymentLinks.paise(order.getTotalAmount()))
            throw new APIException("Payment details do not match");
    }

    public List<OrderDTO> history(String email) {
        return orders.findByEmailOrderByOrderIdDesc(email).stream().filter(o -> !"FAILED".equals(o.getPayment().getPgStatus())).map(this::view).toList();
    }

    public Long byLink(String id) {
        return orders.idByLink(id).orElseThrow(() -> new APIException("Unknown link"));
    }

    public Lookup lookup(Long id,String email) {
        Order order = orders.findById(id).filter(o -> email==null || email.equals(o.getEmail()))
                .orElseThrow(() -> new APIException("Order unavailable"));
        return new Lookup(view(order),order.getPayment().getReferenceId());
    }

    @com.springBoot.ecommerce.catalog.CatalogWrite
    public OrderDTO apply(Long id,PaymentLinks.Link link,boolean creating) {
        Order order = orders.findLockedByOrderId(id).orElseThrow();
        if (!"PAYMENT_PENDING".equals(order.getOrderStatus())) return view(order);
        Payment pay = order.getPayment();
        check(link, pay.getReferenceId(), order);
        if (creating && (!"created".equals(link.status()) || link.amount_paid()!=0))
            throw new APIException("Unexpected initial status");
        if (pay.getLinkId()==null) {
            if ("created".equals(link.status()) && !validCheckoutUrl(link.short_url()))
                throw new APIException("Invalid checkout URL");
            pay.setLinkId(link.id());
            if (validCheckoutUrl(link.short_url())) pay.setCheckoutUrl(link.short_url());
        }
        if (!pay.getLinkId().equals(link.id())) throw new APIException("Incorrect payment link");
        if ("paid".equals(link.status()) && link.amount_paid() == link.amount()) {
            order.setOrderStatus("CONFIRMED");
            pay.setPgStatus("PAID");
            refundPolicy.recordCapture(order,link);
            journal.emit(id,PaymentCompleted);
            journal.record(order,"provider",OrderConfirmed);
        } else if (Set.of("expired","cancelled").contains(link.status()) && link.amount_paid() == 0) {
            restore(order);
            order.setOrderStatus("CANCELLED");
            journal.emit(id,PaymentFailed);
            journal.record(order,"provider",OrderCancelled);
            pay.setPgStatus(link.status().toUpperCase(Locale.ROOT));
        }
        if (!"PAYMENT_PENDING".equals(order.getOrderStatus())) {
            db.update("update payment_intent set state='CLOSED' where order_id=?",id);
        } else if ("created".equals(link.status()) && link.amount_paid()==0) {
            db.update("update payment_intent set due=?,attempts=0 where order_id=? and state='WAITING'",
                    System.currentTimeMillis()+120000,id);
        } else throw new APIException("Payment requires reconciliation");
        return view(order);
    }

    void restore(Order order) {
        order.getOrderItems().stream().sorted(Comparator.comparing(i -> i.getProduct().getProductId()))
                .forEach(i -> {
                    Product p = products.findLockedByProductId(i.getProduct().getProductId()).orElseThrow();
                    p.setQuantity(Math.addExact(p.getQuantity(),i.getQuantity()));
                });
    }

    @com.springBoot.ecommerce.catalog.CatalogWrite
    public void rejected(Long id,String email) {
        users.findLockedByEmail(email).orElseThrow();
        var order = orders.findLockedByOrderId(id).orElseThrow();
        if (!"PAYMENT_PENDING".equals(order.getOrderStatus()) || order.getPayment().getLinkId()!=null) return;
        restore(order);
        Cart cart = carts.findCartByEmail(email);
        for (OrderItem line : order.getOrderItems()) {
            if (cart.getCartItems().stream().anyMatch(i -> i.getProduct().getProductId().equals(line.getProduct().getProductId())))
                continue;
            var item = new CartItem();
            item.setProduct(line.getProduct());
            item.setCart(cart);
            item.setQuantity(line.getQuantity());
            item.setDiscount(line.getDiscount());
            item.setProductPrice(line.getOrderedProductPrice());
            cart.getCartItems().add(item);
            cart.setTotalPrice(cart.getTotalPrice().add(item.getProductPrice().multiply(BigDecimal.valueOf(item.getQuantity()))));
        }
        order.setOrderStatus("CANCELLED");
        order.getPayment().setPgStatus("FAILED");
        db.update("update payment_intent set state='REJECTED' where order_id=?",id);
        journal.record(order,"provider",PaymentFailed);
    }

    OrderDTO view(Order order) {
        Payment pay = order.getPayment();
        var summary = new PaymentDTO(pay.getPaymentMethod(),pay.getPgStatus(),pay.getLinkId(),
                "PENDING".equals(pay.getPgStatus()) ? pay.getCheckoutUrl() : null);
        var items = order.getOrderItems().stream().map(i -> new OrderItemDTO(i.getProduct().getProductId(),
                i.getProductName(),i.getQuantity(),i.getOrderedProductPrice())).toList();
        return new OrderDTO(order.getOrderId(),order.getOrderStatus(),order.getTotalAmount(),
                order.getDeliveryAddress(),items,summary,order.getCouponCode(),order.getCouponDiscount());
    }
}
