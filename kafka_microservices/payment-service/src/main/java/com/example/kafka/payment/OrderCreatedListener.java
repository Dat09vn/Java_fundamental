package com.example.kafka.payment;

import com.example.kafka.events.OrderCreatedEvent;
import com.example.kafka.payment.domain.PaymentRecord;
import com.example.kafka.payment.domain.ProcessedEvent;
import com.example.kafka.payment.repository.PaymentRecordRepository;
import com.example.kafka.payment.repository.ProcessedEventRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OrderCreatedListener {
    private static final Logger LOGGER = LoggerFactory.getLogger(OrderCreatedListener.class);

    private final PaymentRecordRepository paymentRecordRepository;
    private final ProcessedEventRepository processedEventRepository;

    public OrderCreatedListener(
            PaymentRecordRepository paymentRecordRepository,
            ProcessedEventRepository processedEventRepository) {
        this.paymentRecordRepository = paymentRecordRepository;
        this.processedEventRepository = processedEventRepository;
    }

    @KafkaListener(topics = "orders.created", groupId = "payment-service")
    @Transactional
    public void handle(OrderCreatedEvent event) {
        if (event == null || event.eventId() == null || event.eventId().isBlank()) {
            throw new IllegalArgumentException("OrderCreatedEvent eventId must not be null or blank");
        }
        if (processedEventRepository.existsById(event.eventId())) {
            LOGGER.info("Duplicate order-created event ignored: eventId={}", event.eventId());
            return;
        }

        paymentRecordRepository.save(
                new PaymentRecord(
                        event.eventId(),
                        event.orderId(),
                        event.totalAmount(),
                        Instant.now()));
        processedEventRepository.save(new ProcessedEvent(event.eventId(), Instant.now()));
        LOGGER.info(
                "Payment completed: eventId={} order={} amount={}",
                event.eventId(),
                event.orderId(),
                event.totalAmount());
    }
}
