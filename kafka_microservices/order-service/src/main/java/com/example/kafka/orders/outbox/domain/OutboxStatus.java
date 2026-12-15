package com.example.kafka.orders.outbox.domain;

public enum OutboxStatus {
    PENDING,
    SENT,
    FAILED
}
