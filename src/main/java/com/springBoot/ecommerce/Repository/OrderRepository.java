package com.springBoot.ecommerce.Repository;

import com.springBoot.ecommerce.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order,Long> {
    @org.springframework.data.jpa.repository.Query("select o.orderId from Order o where o.payment.linkId = ?1")
    java.util.Optional<Long> idByLink(String linkId);
    java.util.Optional<Order> findByEmailAndRequestKey(String email, String requestKey);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths={"payment","orderItems"})
    java.util.List<Order> findByEmailOrderByOrderIdDesc(String email);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.Optional<Order> findLockedByOrderId(Long orderId);
}
