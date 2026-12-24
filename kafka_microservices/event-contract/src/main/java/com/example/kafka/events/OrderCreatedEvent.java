package com.example.kafka.events;

import java.math.BigDecimal;

public record OrderCreatedEvent(
        String eventId,
        String orderId,
        String customerId,
        String productId,
        int quantity,
        BigDecimal totalAmount,
        String createdAt
) {
}
