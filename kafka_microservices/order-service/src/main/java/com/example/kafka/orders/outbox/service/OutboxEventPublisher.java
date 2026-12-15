package com.example.kafka.orders.outbox.service;

import com.example.kafka.orders.outbox.domain.OutboxStatus;
import com.example.kafka.orders.outbox.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxEventPublisher {
    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxEventPublisher.class);

    private final OutboxEventRepository outboxEventRepository;
    private final OutboxEventDispatcher dispatcher;
    private final OutboxFailureRecorder failureRecorder;
    private final int batchSize;

    public OutboxEventPublisher(
            OutboxEventRepository outboxEventRepository,
            OutboxEventDispatcher dispatcher,
            OutboxFailureRecorder failureRecorder,
            @Value("${outbox.batch-size:100}") int batchSize) {
        this.outboxEventRepository = outboxEventRepository;
        this.dispatcher = dispatcher;
        this.failureRecorder = failureRecorder;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${outbox.poll-delay-ms:1000}")
    public void publishPendingEvents() {
        var events = outboxEventRepository.findByStatusOrderByCreatedAtAsc(
                OutboxStatus.PENDING,
                PageRequest.of(0, batchSize));

        for (var event : events) {
            try {
                dispatcher.publish(event.getEventId());
            } catch (Exception exception) {
                failureRecorder.recordFailure(event.getEventId(), exception);
                LOGGER.error(
                        "Failed to publish outbox event {}",
                        event.getEventId(),
                        exception);
            }
        }
    }
}
