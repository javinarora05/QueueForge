ALTER TABLE jobs ADD COLUMN lease_token UUID;
ALTER TABLE jobs ADD COLUMN lease_expires_at TIMESTAMPTZ;

UPDATE jobs
   SET status = 'QUEUED', worker_id = NULL, updated_at = CURRENT_TIMESTAMP
 WHERE status = 'PROCESSING';

CREATE INDEX idx_jobs_processing_lease_expiry ON jobs (status, lease_expires_at);

CREATE TABLE webhook_replay_audits (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    original_delivery_id UUID NOT NULL REFERENCES webhook_deliveries (id),
    new_delivery_id UUID NOT NULL REFERENCES webhook_deliveries (id),
    actor_api_key_id UUID REFERENCES api_keys (id),
    replayed_at TIMESTAMPTZ NOT NULL,
    outcome VARCHAR(32) NOT NULL
);

CREATE INDEX idx_webhook_replay_audits_tenant_time
    ON webhook_replay_audits (tenant_id, replayed_at DESC);
