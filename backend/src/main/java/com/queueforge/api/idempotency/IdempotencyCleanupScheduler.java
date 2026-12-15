package com.queueforge.api.idempotency;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Component
public class IdempotencyCleanupScheduler {
    private final IdempotencyKeyRepository repository;
    private final Duration retention;

    public IdempotencyCleanupScheduler(IdempotencyKeyRepository repository,
                                       @Value("${queueforge.idempotency.retention:24h}") Duration retention) {
        this.repository = repository;
        this.retention = retention;
    }

    @Scheduled(fixedDelayString = "${queueforge.idempotency.cleanup-interval-ms:3600000}")
    @Transactional
    public void deleteExpiredRecords() {
        repository.deleteByCreatedAtBefore(Instant.now().minus(retention));
    }
}
