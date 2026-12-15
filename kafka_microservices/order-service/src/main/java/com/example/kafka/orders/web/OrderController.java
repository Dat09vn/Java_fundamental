package com.example.kafka.orders.web;

import com.example.kafka.events.OrderCreatedEvent;
import com.example.kafka.orders.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public CompletableFuture<ResponseEntity<OrderCreatedEvent>> createOrder(
            @Valid @RequestBody CreateOrderRequest request) {
        var event = orderService.createOrder(
                request.customerId(),
                request.productId(),
                request.quantity(),
                request.unitPrice());

        return CompletableFuture.completedFuture(ResponseEntity.accepted().body(event));
    }

    public record CreateOrderRequest(
            @NotBlank String customerId,
            @NotBlank String productId,
            @Positive int quantity,
            @Positive BigDecimal unitPrice
    ) {
    }
}
