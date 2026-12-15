package com.queueforge.api.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "webhook_replay_audits")
public class WebhookReplayAudit {
    @Id private UUID id;
    @Column(name = "tenant_id", nullable = false, updatable = false) private UUID tenantId;
    @Column(name = "original_delivery_id", nullable = false, updatable = false) private UUID originalDeliveryId;
    @Column(name = "new_delivery_id", nullable = false, updatable = false) private UUID newDeliveryId;
    @Column(name = "actor_api_key_id", updatable = false) private UUID actorApiKeyId;
    @Column(name = "replayed_at", nullable = false, updatable = false) private Instant replayedAt;
    @Column(nullable = false, length = 32) private String outcome;

    protected WebhookReplayAudit() {}

    public WebhookReplayAudit(UUID id, UUID tenantId, UUID originalDeliveryId, UUID newDeliveryId,
                              UUID actorApiKeyId, Instant replayedAt, String outcome) {
        this.id = id;
        this.tenantId = tenantId;
        this.originalDeliveryId = originalDeliveryId;
        this.newDeliveryId = newDeliveryId;
        this.actorApiKeyId = actorApiKeyId;
        this.replayedAt = replayedAt;
        this.outcome = outcome;
    }
}
