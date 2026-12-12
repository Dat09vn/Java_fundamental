package com.example.kafka.orders;

public enum OutboxStatus {
    PENDING,
    SENT,
    FAILED
}
