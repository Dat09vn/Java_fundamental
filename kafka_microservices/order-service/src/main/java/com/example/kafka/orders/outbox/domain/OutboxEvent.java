package com.example.kafka.orders.outbox.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "OUTBOX_EVENTS")
public class OutboxEvent {
    @Id
    @Column(name = "EVENT_ID", length = 36, nullable = false)
    private String eventId;

    @Column(name = "AGGREGATE_TYPE", length = 100, nullable = false)
    private String aggregateType;

    @Column(name = "AGGREGATE_ID", length = 100, nullable = false)
    private String aggregateId;

    @Column(name = "EVENT_TYPE", length = 100, nullable = false)
    private String eventType;

    @Lob
    @Column(name = "PAYLOAD", nullable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", length = 20, nullable = false)
    private OutboxStatus status;

    @Column(name = "CREATED_AT", nullable = false)
    private Instant createdAt;

    @Column(name = "SENT_AT")
    private Instant sentAt;

    @Column(name = "RETRY_COUNT", nullable = false)
    private int retryCount;

    @Column(name = "LAST_ERROR", length = 1000)
    private String lastError;

    protected OutboxEvent() {
    }

    public OutboxEvent(
            String eventId,
            String aggregateType,
            String aggregateId,
            String eventType,
            String payload,
            Instant createdAt) {
        this.eventId = eventId;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
        this.status = OutboxStatus.PENDING;
        this.createdAt = createdAt;
    }

    public void markSent(Instant sentAt) {
        this.status = OutboxStatus.SENT;
        this.sentAt = sentAt;
        this.lastError = null;
    }

    public void recordFailure(String error, int maxRetries) {
        retryCount++;
        lastError = error;
        status = retryCount >= maxRetries ? OutboxStatus.FAILED : OutboxStatus.PENDING;
    }

    public String getEventId() {
        return eventId;
    }

    public String getAggregateId() {
        return aggregateId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public OutboxStatus getStatus() {
        return status;
    }

    public int getRetryCount() {
        return retryCount;
    }
}
