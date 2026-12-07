package com.example.kafka.notification;

import com.example.kafka.events.OrderCreatedEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderCreatedListener {

    @KafkaListener(topics = "orders.created", groupId = "notification-service")
    public void handle(OrderCreatedEvent event) {
        System.out.printf("Notification: order=%s customer=%s total=%s%n",
                event.orderId(), event.customerId(), event.totalAmount());
    }
}
