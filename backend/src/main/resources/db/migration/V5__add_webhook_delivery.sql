CREATE TABLE webhook_endpoints (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    name VARCHAR(150) NOT NULL,
    target_url VARCHAR(2048) NOT NULL,
    secret_ciphertext TEXT NOT NULL,
    status VARCHAR(20) NOT NULL,
    subscribed_events JSONB NOT NULL,
    max_attempts INTEGER NOT NULL DEFAULT 5,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    last_delivery_at TIMESTAMPTZ
);

CREATE INDEX idx_webhook_endpoints_tenant_status ON webhook_endpoints (tenant_id, status, created_at DESC);

CREATE TABLE webhook_deliveries (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    endpoint_id UUID NOT NULL REFERENCES webhook_endpoints (id),
    event_id UUID NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(32) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    max_attempts INTEGER NOT NULL,
    next_attempt_at TIMESTAMPTZ NOT NULL,
    last_response_status INTEGER,
    last_error VARCHAR(2000),
    worker_id VARCHAR(150),
    processing_started_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    CONSTRAINT uq_webhook_delivery_endpoint_event UNIQUE (endpoint_id, event_id)
);

CREATE INDEX idx_webhook_deliveries_due ON webhook_deliveries (status, next_attempt_at);
CREATE INDEX idx_webhook_deliveries_tenant_created ON webhook_deliveries (tenant_id, created_at DESC);
CREATE INDEX idx_webhook_deliveries_endpoint_created ON webhook_deliveries (endpoint_id, created_at DESC);

CREATE TABLE webhook_delivery_attempts (
    id UUID PRIMARY KEY,
    delivery_id UUID NOT NULL REFERENCES webhook_deliveries (id),
    attempt_number INTEGER NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    duration_ms BIGINT,
    response_status INTEGER,
    error_type VARCHAR(200),
    error_message VARCHAR(2000),
    retryable BOOLEAN NOT NULL,
    CONSTRAINT uq_webhook_attempt_number UNIQUE (delivery_id, attempt_number)
);

CREATE INDEX idx_webhook_attempts_delivery_started ON webhook_delivery_attempts (delivery_id, started_at DESC);
