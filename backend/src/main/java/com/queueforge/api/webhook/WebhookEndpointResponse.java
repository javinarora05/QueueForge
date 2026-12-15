package com.queueforge.api.webhook;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record WebhookEndpointResponse(UUID id, String name, String targetUrl, WebhookEndpoint.Status status,
                                      Set<String> subscribedEvents, Instant createdAt, Instant updatedAt,
                                      Instant lastDeliveryAt) {
    public static WebhookEndpointResponse from(WebhookEndpoint endpoint) {
        return new WebhookEndpointResponse(endpoint.getId(), endpoint.getName(), endpoint.getTargetUrl(), endpoint.getStatus(),
                endpoint.getSubscribedEvents(), endpoint.getCreatedAt(), endpoint.getUpdatedAt(), endpoint.getLastDeliveryAt());
    }
}
