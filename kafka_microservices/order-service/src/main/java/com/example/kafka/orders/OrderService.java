package com.example.kafka.orders;

import com.example.kafka.events.OrderCreatedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private final OrderRepository orderRepository;

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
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

        orderRepository.save(order);

        return new OrderCreatedEvent(
                order.getOrderId(),
                order.getCustomerId(),
                order.getProductId(),
                order.getQuantity(),
                order.getTotalAmount(),
                order.getCreatedAt().toString());
    }
}
