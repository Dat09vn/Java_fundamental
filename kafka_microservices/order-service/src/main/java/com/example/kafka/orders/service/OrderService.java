package com.example.kafka.orders.service;

import com.example.kafka.events.OrderCreatedEvent;
import com.example.kafka.orders.domain.Order;
import com.example.kafka.orders.outbox.domain.OutboxEvent;
import com.example.kafka.orders.outbox.repository.OutboxEventRepository;
import com.example.kafka.orders.repository.OrderRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private final OrderRepository orderRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OrderService(
            OrderRepository orderRepository,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public OrderCreatedEvent createOrder(
            String customerId,
            String productId,
            int quantity,
            BigDecimal unitPrice) {
        var createdAt = Instant.now();
        var order = new Order(
                UUID.randomUUID().toString(),
                customerId,
                productId,
                quantity,
                unitPrice.multiply(BigDecimal.valueOf(quantity)),
                createdAt);

        var eventId = UUID.randomUUID().toString();
        var event = new OrderCreatedEvent(
                eventId,
                order.getOrderId(),
                order.getCustomerId(),
                order.getProductId(),
                order.getQuantity(),
                order.getTotalAmount(),
                order.getCreatedAt().toString());

        orderRepository.save(order);
        outboxEventRepository.save(new OutboxEvent(
                eventId,
                "Order",
                order.getOrderId(),
                "OrderCreatedEvent",
                serialize(event),
                createdAt));

        return event;
    }

    private String serialize(OrderCreatedEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize order-created event", exception);
        }
    }
}
