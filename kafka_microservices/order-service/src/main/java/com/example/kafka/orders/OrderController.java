package com.example.kafka.orders;

import com.example.kafka.events.OrderCreatedEvent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private static final String ORDER_CREATED_TOPIC = "orders.created";

    private final KafkaTemplate<String, OrderCreatedEvent> kafkaTemplate;

    public OrderController(KafkaTemplate<String, OrderCreatedEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @PostMapping
    public CompletableFuture<ResponseEntity<OrderCreatedEvent>> createOrder(
            @Valid @RequestBody CreateOrderRequest request) {
        var event = new OrderCreatedEvent(
                UUID.randomUUID().toString(),
                request.customerId(),
                request.productId(),
                request.quantity(),
                request.unitPrice().multiply(BigDecimal.valueOf(request.quantity())),
                Instant.now().toString());

        return kafkaTemplate.send(ORDER_CREATED_TOPIC, event.orderId(), event)
                .thenApply(result -> ResponseEntity.accepted().body(event));
    }

    public record CreateOrderRequest(
            @NotBlank String customerId,
            @NotBlank String productId,
            @Positive int quantity,
            @Positive BigDecimal unitPrice
    ) {
    }
}
