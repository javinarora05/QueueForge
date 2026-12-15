package com.queueforge.api.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "webhook_delivery_attempts")
public class WebhookDeliveryAttempt {
    @Id private UUID id;
    @Column(name = "delivery_id", nullable = false, updatable = false) private UUID deliveryId;
    @Column(name = "attempt_number", nullable = false, updatable = false) private int attemptNumber;
    @Column(name = "started_at", nullable = false, updatable = false) private Instant startedAt;
    @Column(name = "finished_at") private Instant finishedAt;
    @Column(name = "duration_ms") private Long durationMs;
    @Column(name = "response_status") private Integer responseStatus;
    @Column(name = "error_type", length = 200) private String errorType;
    @Column(name = "error_message", length = 2000) private String errorMessage;
    @Column(nullable = false) private boolean retryable;

    protected WebhookDeliveryAttempt() {}

    public WebhookDeliveryAttempt(UUID id, UUID deliveryId, int attemptNumber, Instant startedAt) {
        this.id = id; this.deliveryId = deliveryId; this.attemptNumber = attemptNumber; this.startedAt = startedAt;
    }
    public UUID getId() { return id; }
    public UUID getDeliveryId() { return deliveryId; }
    public int getAttemptNumber() { return attemptNumber; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public Long getDurationMs() { return durationMs; }
    public Integer getResponseStatus() { return responseStatus; }
    public String getErrorType() { return errorType; }
    public String getErrorMessage() { return errorMessage; }
    public boolean isRetryable() { return retryable; }

    public void finish(Instant finishedAt, int responseStatus, String errorType, String errorMessage, boolean retryable) {
        this.finishedAt = finishedAt;
        this.durationMs = java.time.Duration.between(startedAt, finishedAt).toMillis();
        this.responseStatus = responseStatus;
        this.errorType = errorType;
        this.errorMessage = errorMessage;
        this.retryable = retryable;
    }
}
