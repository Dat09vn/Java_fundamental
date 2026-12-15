package com.example.kafka.orders.outbox.service;

import com.example.kafka.orders.outbox.repository.OutboxEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxFailureRecorder {
    private final OutboxEventRepository outboxEventRepository;
    private final int maxRetries;

    public OutboxFailureRecorder(
            OutboxEventRepository outboxEventRepository,
            @Value("${outbox.max-retries:10}") int maxRetries) {
        this.outboxEventRepository = outboxEventRepository;
        this.maxRetries = maxRetries;
    }

    @Transactional
    public void recordFailure(String eventId, Exception exception) {
        var event = outboxEventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Outbox event not found: " + eventId));
        event.recordFailure(errorMessage(exception), maxRetries);
    }

    private String errorMessage(Exception exception) {
        var message = exception.getMessage();
        if (message == null || message.isBlank()) {
            message = exception.getClass().getSimpleName();
        }
        return message.substring(0, Math.min(message.length(), 1000));
    }
}
