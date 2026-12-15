package com.queueforge.api.job;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record JobResponse(
        UUID id,
        UUID tenantId,
        String type,
        JsonNode payload,
        JobStatus status,
        int priority,
        int attempts,
        int executionAttempts,
        int maxAttempts,
        Instant createdAt,
        Instant updatedAt,
        Instant scheduledAt,
        Instant startedAt,
        Instant completedAt,
        Instant nextRetryAt,
        String lastError,
        String workerId
) {
    public static JobResponse from(Job job) {
        return new JobResponse(job.getId(), job.getTenantId(), job.getType(), job.getPayload(), job.getStatus(), job.getPriority(),
                job.getAttempts(), job.getExecutionAttempts(), job.getMaxAttempts(), job.getCreatedAt(), job.getUpdatedAt(), job.getScheduledAt(),
                job.getStartedAt(), job.getCompletedAt(), job.getNextRetryAt(), job.getLastError(), job.getWorkerId());
    }
}
