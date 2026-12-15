package com.queueforge.api.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

public record WebhookDeliveryResponse(UUID id, UUID endpointId, UUID eventId, String eventType, JsonNode payload,
                                      WebhookDelivery.Status status, int attemptCount, int maxAttempts,
                                      Instant nextAttemptAt, Integer lastResponseStatus, String lastError,
                                      Instant createdAt, Instant completedAt) {
    public static WebhookDeliveryResponse from(WebhookDelivery d) {
        return new WebhookDeliveryResponse(d.getId(), d.getEndpointId(), d.getEventId(), d.getEventType(), d.getPayload(),
                d.getStatus(), d.getAttemptCount(), d.getMaxAttempts(), d.getNextAttemptAt(), d.getLastResponseStatus(),
                d.getLastError(), d.getCreatedAt(), d.getCompletedAt());
    }
}
