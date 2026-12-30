package com.springBoot.ecommerce.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Data
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "order_items")
public class OrderItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long orderItemId;

    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    private Long sellerSnapshot;
    // Older snapshots may be V6 backfills. Only new checkouts can attest provenance.
    private boolean sellerVerified;
    private Integer quantity;
    private String productName;
    private java.math.BigDecimal discount;
    private  java.math.BigDecimal orderedProductPrice;

}
