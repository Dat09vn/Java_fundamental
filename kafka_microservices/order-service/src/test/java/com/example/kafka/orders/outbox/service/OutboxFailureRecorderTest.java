package com.example.kafka.orders.outbox.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.example.kafka.orders.outbox.domain.OutboxEvent;
import com.example.kafka.orders.outbox.domain.OutboxStatus;
import com.example.kafka.orders.outbox.repository.OutboxEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class OutboxFailureRecorderTest {
    @Test
    void marksEventFailedAfterMaximumRetries() throws Exception {
        var repository = Mockito.mock(OutboxEventRepository.class);
        var event = new OutboxEvent(
                "event-1",
                "Order",
                "order-1",
                "OrderCreatedEvent",
                new ObjectMapper().writeValueAsString(new com.example.kafka.events.OrderCreatedEvent(
                        "event-1",
                        "order-1",
                        "customer-1",
                        "product-1",
                        1,
                        new BigDecimal("10.00"),
                        Instant.parse("2026-12-11T00:00:00Z").toString())),
                Instant.parse("2026-12-11T00:00:00Z"));
        when(repository.findById("event-1")).thenReturn(Optional.of(event));
        var recorder = new OutboxFailureRecorder(repository, 1);

        recorder.recordFailure("event-1", new IllegalStateException("broker unavailable"));

        assertThat(event.getRetryCount()).isEqualTo(1);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
    }
}
