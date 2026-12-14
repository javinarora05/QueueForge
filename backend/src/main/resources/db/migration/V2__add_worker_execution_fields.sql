ALTER TABLE jobs ADD COLUMN worker_id VARCHAR(150);
ALTER TABLE jobs ADD COLUMN execution_attempts INTEGER NOT NULL DEFAULT 0;

CREATE INDEX idx_jobs_processing_worker ON jobs (status, worker_id);
