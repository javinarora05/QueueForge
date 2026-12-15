package com.queueforge.api.idempotency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "idempotency_keys")
public class IdempotencyKey {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "key_value", nullable = false, length = 200, updatable = false)
    private String keyValue;

    @Column(name = "request_hash", nullable = false, length = 64, updatable = false)
    private String requestHash;

    @Column(name = "job_id", nullable = false, updatable = false)
    private UUID jobId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected IdempotencyKey() {
    }

    public IdempotencyKey(UUID id, UUID tenantId, String keyValue, String requestHash, UUID jobId) {
        this.id = id;
        this.tenantId = tenantId;
        this.keyValue = keyValue;
        this.requestHash = requestHash;
        this.jobId = jobId;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getKeyValue() { return keyValue; }
    public String getRequestHash() { return requestHash; }
    public UUID getJobId() { return jobId; }
    public Instant getCreatedAt() { return createdAt; }
}
