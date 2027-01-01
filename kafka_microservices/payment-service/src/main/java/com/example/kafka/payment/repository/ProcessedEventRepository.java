package com.example.kafka.payment.repository;

import com.example.kafka.payment.domain.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {
    @Modifying
    @Query(
            value =
                    """
                    MERGE INTO PROCESSED_EVENTS target
                    USING (SELECT :eventId AS EVENT_ID FROM dual) source
                    ON (target.EVENT_ID = source.EVENT_ID)
                    WHEN NOT MATCHED THEN
                        INSERT (EVENT_ID, PROCESSED_AT)
                        VALUES (source.EVENT_ID, SYSTIMESTAMP)
                    """,
            nativeQuery = true)
    int tryClaimEvent(@Param("eventId") String eventId);
}
