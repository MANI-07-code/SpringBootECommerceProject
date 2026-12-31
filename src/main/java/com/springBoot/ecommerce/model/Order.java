package com.springBoot.ecommerce.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Data
@Table(name = "orders", uniqueConstraints = @UniqueConstraint(columnNames = {"email","request_key"}))
@AllArgsConstructor
@NoArgsConstructor
public class Order {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long orderId;
    @Column(name="request_key", nullable=false, length=80)
    private String requestKey;
    @Column(length=2048)
    private String deliveryAddress;
    private Long originalAddressId;

    @Email@Column(nullable = false)
    private String email;

    @OneToMany(mappedBy = "order",cascade = {CascadeType.PERSIST,CascadeType.MERGE})
    private List<OrderItem> orderItems = new ArrayList<>();

    @OneToOne
    @JoinColumn(name = "payment_id")
    private Payment payment;

    private LocalDate orderDate;
    private java.math.BigDecimal totalAmount;
    private String orderStatus;
    @Column(length=32)
    private String couponCode;
    @Column(precision=38,scale=2,nullable=false)
    private java.math.BigDecimal couponDiscount = java.math.BigDecimal.ZERO;

}
