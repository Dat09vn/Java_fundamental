package com.example.kafka.notification;

import com.example.kafka.events.OrderCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderCreatedListener {
    private static final Logger log = LoggerFactory.getLogger(OrderCreatedListener.class);

    private final boolean retryTestEnabled;

    public OrderCreatedListener(
            @Value("${notification.retry-test.enabled:false}") boolean retryTestEnabled) {
        this.retryTestEnabled = retryTestEnabled;
    }

    @KafkaListener(topics = "orders.created", groupId = "notification-service")
    public void handle(OrderCreatedEvent event) {
        if (event == null) {
            log.error("Received null OrderCreatedEvent from orders.created");
            throw new IllegalArgumentException("OrderCreatedEvent must not be null");
        }
        if (retryTestEnabled && "retry-test".equals(event.orderId())) {
            throw new IllegalStateException("Intentional retry test failure");
        }
        log.info("Notification: order={} customer={} total={}",
                event.orderId(), event.customerId(), event.totalAmount());
    }
}
