package com.queueforge.api.job;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record CreateJobRequest(
        @NotBlank(message = "type is required") String type,
        @NotNull(message = "payload is required") JsonNode payload,
        @Min(value = 0, message = "priority must be zero or greater") @Max(value = 100, message = "priority must be at most 100") Integer priority,
        @Min(value = 1, message = "maxAttempts must be at least 1") @Max(value = 20, message = "maxAttempts must be at most 20") Integer maxAttempts,
        Instant scheduledAt
) {
    public int effectivePriority() { return priority == null ? 0 : priority; }
    public int effectiveMaxAttempts(int defaultMaxAttempts) { return maxAttempts == null ? defaultMaxAttempts : maxAttempts; }
    public Instant effectiveScheduledAt() { return scheduledAt == null ? Instant.now() : scheduledAt; }
}
