CREATE INDEX idx_jobs_status_created_at ON jobs (status, created_at DESC);
CREATE INDEX idx_jobs_tenant_updated_at ON jobs (tenant_id, updated_at DESC);
CREATE INDEX idx_outbox_status_created_id ON outbox_events (status, created_at, id);
CREATE INDEX idx_webhook_deliveries_status_next_id ON webhook_deliveries (status, next_attempt_at, id);
