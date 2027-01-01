package com.example.kafka.payment;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.kafka.events.OrderCreatedEvent;
import com.example.kafka.payment.repository.PaymentRecordRepository;
import com.example.kafka.payment.repository.ProcessedEventRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class OrderCreatedListenerTest {
    @Test
    void ignoresDuplicateEventId() {
        var paymentRecords = Mockito.mock(PaymentRecordRepository.class);
        var processedEvents = Mockito.mock(ProcessedEventRepository.class);
        var listener = new OrderCreatedListener(paymentRecords, processedEvents);
        var event = new OrderCreatedEvent(
                "event-1",
                "order-1",
                "customer-1",
                "product-1",
                1,
                new BigDecimal("10.00"),
                "2026-12-24T00:00:00Z");
        when(processedEvents.tryClaimEvent("event-1")).thenReturn(0);

        listener.handle(event);

        verify(paymentRecords, never()).save(Mockito.any());
        verify(processedEvents, never()).save(Mockito.any());
    }

    @Test
    void processesEventWhenClaimSucceeds() {
        var paymentRecords = Mockito.mock(PaymentRecordRepository.class);
        var processedEvents = Mockito.mock(ProcessedEventRepository.class);
        var listener = new OrderCreatedListener(paymentRecords, processedEvents);
        var event = new OrderCreatedEvent(
                "event-1",
                "order-1",
                "customer-1",
                "product-1",
                1,
                new BigDecimal("10.00"),
                "2026-12-24T00:00:00Z");
        when(processedEvents.tryClaimEvent("event-1")).thenReturn(1);

        listener.handle(event);

        verify(paymentRecords).save(Mockito.any());
        verify(processedEvents, never()).save(Mockito.any());
    }
}
