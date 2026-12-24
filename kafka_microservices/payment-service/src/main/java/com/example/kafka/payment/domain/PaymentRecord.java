package com.example.kafka.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "PAYMENT_RECORDS")
public class PaymentRecord {
    @Id
    @Column(name = "PAYMENT_ID", length = 36)
    private String paymentId;

    @Column(name = "ORDER_ID", length = 36, nullable = false)
    private String orderId;

    @Column(name = "AMOUNT", precision = 19, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "STATUS", length = 20, nullable = false)
    private String status;

    @Column(name = "CREATED_AT", nullable = false)
    private Instant createdAt;

    protected PaymentRecord() {
    }

    public PaymentRecord(String paymentId, String orderId, BigDecimal amount, Instant createdAt) {
        this.paymentId = paymentId;
        this.orderId = orderId;
        this.amount = amount;
        this.status = "COMPLETED";
        this.createdAt = createdAt;
    }
}
