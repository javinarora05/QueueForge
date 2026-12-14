ALTER TABLE jobs ADD COLUMN next_retry_at TIMESTAMPTZ;

CREATE TABLE job_attempts (
    id UUID PRIMARY KEY,
    job_id UUID NOT NULL REFERENCES jobs (id),
    attempt_number INTEGER NOT NULL,
    worker_id VARCHAR(150) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    duration_ms BIGINT,
    outcome VARCHAR(20),
    error_type VARCHAR(200),
    error_message VARCHAR(2000),
    retryable BOOLEAN,
    CONSTRAINT uq_job_attempt_number UNIQUE (job_id, attempt_number)
);

CREATE INDEX idx_job_attempts_job_started ON job_attempts (job_id, started_at DESC);
CREATE INDEX idx_jobs_retry_due ON jobs (status, next_retry_at);
