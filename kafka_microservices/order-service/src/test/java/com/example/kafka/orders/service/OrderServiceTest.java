package com.example.kafka.orders.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.example.kafka.orders.domain.Order;
import com.example.kafka.orders.outbox.domain.OutboxEvent;
import com.example.kafka.orders.outbox.domain.OutboxStatus;
import com.example.kafka.orders.outbox.repository.OutboxEventRepository;
import com.example.kafka.orders.repository.OrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

class OrderServiceTest {
    @Test
    void createsOrderAndOutboxEventInSameServiceTransaction() throws Exception {
        var orderRepository = Mockito.mock(OrderRepository.class);
        var outboxEventRepository = Mockito.mock(OutboxEventRepository.class);
        var objectMapper = new ObjectMapper();
        var service = new OrderService(
                orderRepository,
                outboxEventRepository,
                objectMapper);

        var event = service.createOrder(
                "customer-1",
                "product-1",
                2,
                new BigDecimal("19.99"));

        var orderCaptor = ArgumentCaptor.forClass(Order.class);
        var outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(orderRepository).save(orderCaptor.capture());
        verify(outboxEventRepository).save(outboxCaptor.capture());

        assertThat(event.orderId()).isEqualTo(orderCaptor.getValue().getOrderId());
        assertThat(event.totalAmount()).isEqualByComparingTo("39.98");
        assertThat(outboxCaptor.getValue().getAggregateId()).isEqualTo(event.orderId());
        assertThat(outboxCaptor.getValue().getEventType()).isEqualTo("OrderCreatedEvent");
        assertThat(outboxCaptor.getValue().getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(objectMapper.readValue(
                outboxCaptor.getValue().getPayload(),
                com.example.kafka.events.OrderCreatedEvent.class))
                .isEqualTo(event);
    }
}
