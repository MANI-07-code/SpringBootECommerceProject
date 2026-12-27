package com.springBoot.ecommerce.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Data
@Table(name = "payments")
@AllArgsConstructor
@NoArgsConstructor

public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long paymentId;

    @OneToOne(mappedBy = "payment")
    private  Order order;

    @NotBlank
    @Size(min =3,message = "Payment method must contain at least 3 characters")
    private String paymentMethod;

    @Column(unique=true)
    private String linkId;
    private String pgStatus;
    private String checkoutUrl;
    private String referenceId;

    public Payment(String  paymentMethod, String linkId, String pgStatus, String checkoutUrl, String referenceId) {
        this.paymentMethod = paymentMethod;
        this.linkId = linkId;
        this.pgStatus = pgStatus;
        this.checkoutUrl = checkoutUrl;
        this.referenceId = referenceId;
    }
}
