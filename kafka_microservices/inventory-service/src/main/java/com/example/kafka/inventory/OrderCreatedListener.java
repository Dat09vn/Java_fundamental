package com.example.kafka.inventory;

import com.example.kafka.events.OrderCreatedEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderCreatedListener {

    @KafkaListener(topics = "orders.created", groupId = "inventory-service")
    public void handle(OrderCreatedEvent event) {
        System.out.printf("Inventory received order=%s product=%s quantity=%d%n",
                event.orderId(), event.productId(), event.quantity());
    }
}
