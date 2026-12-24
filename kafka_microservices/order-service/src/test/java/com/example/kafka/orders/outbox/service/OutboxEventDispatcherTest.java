package com.example.kafka.orders.outbox.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.kafka.events.OrderCreatedEvent;
import com.example.kafka.orders.outbox.domain.OutboxEvent;
import com.example.kafka.orders.outbox.domain.OutboxStatus;
import com.example.kafka.orders.outbox.repository.OutboxEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.kafka.core.KafkaTemplate;

class OutboxEventDispatcherTest {
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final OutboxEventRepository repository = Mockito.mock(OutboxEventRepository.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, OrderCreatedEvent> kafkaTemplate =
            (KafkaTemplate<String, OrderCreatedEvent>) Mockito.mock(KafkaTemplate.class);
    private final OutboxEventDispatcher dispatcher =
            new OutboxEventDispatcher(repository, kafkaTemplate, objectMapper);

    @Test
    void publishesPendingEventAndMarksItSent() throws Exception {
        var event = orderCreatedEvent();
        var outboxEvent = outboxEvent(event);
        when(repository.findByIdForUpdate(event.orderId())).thenReturn(Optional.of(outboxEvent));
        when(kafkaTemplate.send(eq("orders.created"), eq(event.orderId()), any()))
                .thenReturn(CompletableFuture.completedFuture(null));

        dispatcher.publish(event.orderId());

        verify(kafkaTemplate).send("orders.created", event.orderId(), event);
        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxStatus.SENT);
    }

    @Test
    void leavesEventPendingWhenKafkaPublishFails() throws Exception {
        var event = orderCreatedEvent();
        var outboxEvent = outboxEvent(event);
        when(repository.findByIdForUpdate(event.orderId())).thenReturn(Optional.of(outboxEvent));
        when(kafkaTemplate.send(eq("orders.created"), eq(event.orderId()), any()))
                .thenReturn(CompletableFuture.failedFuture(
                        new IllegalStateException("broker unavailable")));

        assertThatThrownBy(() -> dispatcher.publish(event.orderId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Could not publish outbox event");

        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxStatus.PENDING);
    }

    private OutboxEvent outboxEvent(OrderCreatedEvent event) throws Exception {
        return new OutboxEvent(
                "event-1",
                "Order",
                event.orderId(),
                "OrderCreatedEvent",
                objectMapper.writeValueAsString(event),
                Instant.parse("2026-12-11T00:00:00Z"));
    }

    private OrderCreatedEvent orderCreatedEvent() {
        return new OrderCreatedEvent(
                "event-1",
                "order-1",
                "customer-1",
                "product-1",
                2,
                new BigDecimal("39.98"),
                "2026-12-11T00:00:00Z");
    }
}
