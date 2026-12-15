package com.example.kafka.orders.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "ORDER_RECORDS")
public class Order {
    @Id
    @Column(name = "ORDER_ID", length = 36, nullable = false)
    private String orderId;

    @Column(name = "CUSTOMER_ID", length = 100, nullable = false)
    private String customerId;

    @Column(name = "PRODUCT_ID", length = 100, nullable = false)
    private String productId;

    @Column(name = "QUANTITY", nullable = false)
    private int quantity;

    @Column(name = "TOTAL_AMOUNT", precision = 19, scale = 2, nullable = false)
    private BigDecimal totalAmount;

    @Column(name = "CREATED_AT", nullable = false)
    private Instant createdAt;

    protected Order() {
    }

    public Order(
            String orderId,
            String customerId,
            String productId,
            int quantity,
            BigDecimal totalAmount,
            Instant createdAt) {
        this.orderId = orderId;
        this.customerId = customerId;
        this.productId = productId;
        this.quantity = quantity;
        this.totalAmount = totalAmount;
        this.createdAt = createdAt;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getProductId() {
        return productId;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
