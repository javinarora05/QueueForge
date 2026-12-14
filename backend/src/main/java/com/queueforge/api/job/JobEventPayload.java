package com.queueforge.api.job;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record JobEventPayload(UUID id, String type, JsonNode payload, int priority,
                              int maxAttempts, Instant scheduledAt) {
}
