package com.queueforge.api.outbox;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {
    default List<OutboxEvent> findPendingBatch(int batchSize) {
        return findByStatusOrderByCreatedAtAsc(OutboxEvent.Status.PENDING, PageRequest.of(0, batchSize));
    }

    List<OutboxEvent> findByStatusOrderByCreatedAtAsc(OutboxEvent.Status status, org.springframework.data.domain.Pageable pageable);
}
