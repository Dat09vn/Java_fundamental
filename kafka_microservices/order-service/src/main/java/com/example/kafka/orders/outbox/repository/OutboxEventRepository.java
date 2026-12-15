package com.example.kafka.orders.outbox.repository;

import com.example.kafka.orders.outbox.domain.OutboxEvent;
import com.example.kafka.orders.outbox.domain.OutboxStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, String> {
    List<OutboxEvent> findByStatusOrderByCreatedAtAsc(OutboxStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select event from OutboxEvent event where event.eventId = :eventId")
    Optional<OutboxEvent> findByIdForUpdate(@Param("eventId") String eventId);
}
