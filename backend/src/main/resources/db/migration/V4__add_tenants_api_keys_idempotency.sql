CREATE TABLE tenants (
    id UUID PRIMARY KEY,
    name VARCHAR(150) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL
);

INSERT INTO tenants (id, name, created_at)
VALUES ('00000000-0000-0000-0000-000000000001', 'legacy-default', CURRENT_TIMESTAMP);

ALTER TABLE jobs ADD COLUMN tenant_id UUID;
UPDATE jobs SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE jobs ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE jobs ADD CONSTRAINT fk_jobs_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id);
CREATE INDEX idx_jobs_tenant_created ON jobs (tenant_id, created_at DESC);
CREATE INDEX idx_jobs_tenant_status_created ON jobs (tenant_id, status, created_at DESC);

CREATE TABLE api_keys (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    name VARCHAR(150) NOT NULL,
    key_hash VARCHAR(64) NOT NULL UNIQUE,
    key_prefix VARCHAR(24) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    last_used_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ
);

CREATE INDEX idx_api_keys_tenant_created ON api_keys (tenant_id, created_at DESC);
CREATE INDEX idx_api_keys_status_expiry ON api_keys (status, expires_at);

CREATE TABLE idempotency_keys (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    key_value VARCHAR(200) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    job_id UUID NOT NULL REFERENCES jobs (id),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_idempotency_tenant_key UNIQUE (tenant_id, key_value)
);

CREATE INDEX idx_idempotency_created ON idempotency_keys (created_at);
