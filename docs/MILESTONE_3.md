# QueueForge Milestone 3 — Retry Engine and Dead Letter Queue

## Architectural decisions

The PostgreSQL job row remains the source of truth. Redis carries delivery notifications, not authoritative state. A failed worker execution is acknowledged only after PostgreSQL has durably recorded the attempt and either scheduled a retry or moved the job to `DEAD`.

Each execution creates an immutable `job_attempts` row. The row stores the worker, attempt number, timestamps, duration, outcome, error metadata, and retryability. Previous attempts are never overwritten.

## State transitions

```text
QUEUED --claim--> PROCESSING --success--> COMPLETED
                         |
                         +--transient failure--> RETRY_SCHEDULED
                         |                         |
                         |                         +--due scheduler--> QUEUED
                         |
                         +--permanent/exhausted--> DEAD

QUEUED or RETRY_SCHEDULED --cancel--> CANCELLED
```

The transitions are implemented as conditional SQL updates that include the current state and worker owner. A worker cannot complete or reschedule a job after ownership has been lost.

## Retry calculation

For attempt `n`, the base delay is:

```text
min(initialDelay * multiplier^(n - 1), maxDelay)
```

The default values are 2 seconds, multiplier 2, and maximum 5 minutes. When enabled, a random factor in the range `0.80..1.20` is applied as jitter. The retry timestamp is persisted in `jobs.next_retry_at`.

The scheduler finds due `RETRY_SCHEDULED` job IDs, conditionally transitions each to `QUEUED`, and creates a new outbox event in the same transaction. The existing outbox dispatcher then publishes the retry event to Redis.

## Dead Letter Queue

`DEAD` jobs form the DLQ. A job becomes `DEAD` immediately for a permanent failure or after a retryable failure reaches `maxAttempts`. The final error remains on the job, and all attempts remain available through:

```text
GET /api/v1/jobs/dead
GET /api/v1/jobs/{id}/attempts
```

## Failure classification

Handlers may throw `RetryableJobException` for transient provider/dependency failures or `PermanentJobException` for invalid input and unsupported job types. Unknown handler types are treated as permanent failures. Other runtime failures default to retryable because infrastructure failures are commonly transient.

## Recovery behavior

The existing worker recovery loop requeues stale `PROCESSING` jobs after the configured lease duration. The next Redis pending-message recovery can then claim and execute the job again. A worker crash therefore leaves both the database state and Redis pending entry recoverable after restart.

## Configuration

Relevant environment-backed properties:

- `QUEUEFORGE_RETRY_INITIAL_DELAY`
- `QUEUEFORGE_RETRY_MAX_ATTEMPTS`
- `QUEUEFORGE_RETRY_BACKOFF_MULTIPLIER`
- `QUEUEFORGE_RETRY_MAX_DELAY`
- `QUEUEFORGE_RETRY_JITTER_ENABLED`
- `QUEUEFORGE_RETRY_JITTER_RATIO`
- `QUEUEFORGE_RETRY_SCHEDULER_INTERVAL_MS`

## Demonstration

Submit a transient failure:

```powershell
Invoke-RestMethod -Method Post http://localhost:8080/api/v1/jobs `
  -ContentType 'application/json' `
  -Body '{"type":"SEND_EMAIL","payload":{"to":"demo@example.com","simulateFailure":"transient"},"maxAttempts":3}'
```

Inspect retry state and attempts:

```powershell
Invoke-RestMethod http://localhost:8080/api/v1/jobs/{id}
Invoke-RestMethod http://localhost:8080/api/v1/jobs/{id}/attempts
Invoke-RestMethod http://localhost:8080/api/v1/jobs/dead
```
