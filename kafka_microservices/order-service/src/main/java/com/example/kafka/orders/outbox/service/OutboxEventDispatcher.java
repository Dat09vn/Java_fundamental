package com.example.kafka.orders.outbox.service;

import com.example.kafka.events.OrderCreatedEvent;
import com.example.kafka.orders.outbox.domain.OutboxEvent;
import com.example.kafka.orders.outbox.domain.OutboxStatus;
import com.example.kafka.orders.outbox.repository.OutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxEventDispatcher {
    private static final String ORDER_CREATED_TOPIC = "orders.created";

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, OrderCreatedEvent> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OutboxEventDispatcher(
            OutboxEventRepository outboxEventRepository,
            KafkaTemplate<String, OrderCreatedEvent> kafkaTemplate,
            ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void publish(String eventId) {
        var event = outboxEventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new IllegalStateException("Outbox event not found: " + eventId));

        if (event.getStatus() != OutboxStatus.PENDING) {
            return;
        }

        var orderCreatedEvent = deserialize(event);
        try {
            kafkaTemplate.send(
                            ORDER_CREATED_TOPIC,
                            orderCreatedEvent.orderId(),
                            orderCreatedEvent)
                    .get();
        } catch (Exception exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException(
                    "Could not publish outbox event: " + eventId,
                    exception);
        }

        event.markSent(Instant.now());
    }

    private OrderCreatedEvent deserialize(OutboxEvent event) {
        if (!"OrderCreatedEvent".equals(event.getEventType())) {
            throw new IllegalStateException("Unsupported outbox event type: " + event.getEventType());
        }

        try {
            return objectMapper.readValue(event.getPayload(), OrderCreatedEvent.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Could not deserialize outbox event: " + event.getEventId(),
                    exception);
        }
    }
}
