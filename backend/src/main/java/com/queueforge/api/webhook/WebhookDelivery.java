package com.queueforge.api.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "webhook_deliveries")
public class WebhookDelivery {
    public enum Status { PENDING, PROCESSING, RETRY_SCHEDULED, SUCCEEDED, FAILED }

    @Id
    private UUID id;
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;
    @Column(name = "endpoint_id", nullable = false, updatable = false)
    private UUID endpointId;
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;
    @Column(name = "event_type", nullable = false, length = 100, updatable = false)
    private String eventType;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb", updatable = false)
    private JsonNode payload;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Status status;
    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;
    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;
    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;
    @Column(name = "last_response_status")
    private Integer lastResponseStatus;
    @Column(name = "last_error", length = 2000)
    private String lastError;
    @Column(name = "worker_id", length = 150)
    private String workerId;
    @Column(name = "processing_started_at")
    private Instant processingStartedAt;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "completed_at")
    private Instant completedAt;

    protected WebhookDelivery() {}

    public WebhookDelivery(UUID id, UUID tenantId, UUID endpointId, UUID eventId, String eventType,
                           JsonNode payload, int maxAttempts) {
        this.id = id;
        this.tenantId = tenantId;
        this.endpointId = endpointId;
        this.eventId = eventId;
        this.eventType = eventType;
        this.payload = payload;
        this.status = Status.PENDING;
        this.maxAttempts = maxAttempts;
        this.nextAttemptAt = Instant.now();
        this.createdAt = this.nextAttemptAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getEndpointId() { return endpointId; }
    public UUID getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public JsonNode getPayload() { return payload; }
    public Status getStatus() { return status; }
    public int getAttemptCount() { return attemptCount; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Integer getLastResponseStatus() { return lastResponseStatus; }
    public String getLastError() { return lastError; }
    public String getWorkerId() { return workerId; }
    public Instant getProcessingStartedAt() { return processingStartedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
}
