package com.queueforge.api.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "webhook_endpoints")
public class WebhookEndpoint {
    public enum Status { ACTIVE, DISABLED }

    @Id
    private UUID id;
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;
    @Column(nullable = false, length = 150)
    private String name;
    @Column(name = "target_url", nullable = false, length = 2048)
    private String targetUrl;
    @Column(name = "secret_ciphertext", nullable = false, columnDefinition = "text")
    private String secretCiphertext;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "subscribed_events", nullable = false, columnDefinition = "jsonb")
    private Set<String> subscribedEvents;
    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Column(name = "last_delivery_at")
    private Instant lastDeliveryAt;

    protected WebhookEndpoint() {}

    public WebhookEndpoint(UUID id, UUID tenantId, String name, String targetUrl, String secretCiphertext,
                           Set<String> subscribedEvents, int maxAttempts) {
        this.id = id;
        this.tenantId = tenantId;
        this.name = name;
        this.targetUrl = targetUrl;
        this.secretCiphertext = secretCiphertext;
        this.subscribedEvents = subscribedEvents;
        this.maxAttempts = maxAttempts;
        this.status = Status.ACTIVE;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getName() { return name; }
    public String getTargetUrl() { return targetUrl; }
    public String getSecretCiphertext() { return secretCiphertext; }
    public Status getStatus() { return status; }
    public Set<String> getSubscribedEvents() { return subscribedEvents; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getLastDeliveryAt() { return lastDeliveryAt; }

    public void update(String name, String targetUrl, String secretCiphertext, Set<String> events, Status status, Integer maxAttempts) {
        this.name = name;
        this.targetUrl = targetUrl;
        if (secretCiphertext != null) this.secretCiphertext = secretCiphertext;
        this.subscribedEvents = events;
        this.status = status;
        if (maxAttempts != null) this.maxAttempts = maxAttempts;
        this.updatedAt = Instant.now();
    }

    public void markDelivered(Instant timestamp) {
        this.lastDeliveryAt = timestamp;
        this.updatedAt = timestamp;
    }
}
