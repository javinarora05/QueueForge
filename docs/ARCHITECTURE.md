# QueueForge Architecture

```text
API client
  -> Spring Security/API key filter -> tenant-scoped controllers
  -> PostgreSQL transaction: job + idempotency record + outbox event
  -> outbox dispatcher -> Redis Stream / consumer group
  -> conditional PostgreSQL claim -> bounded worker executor -> handler
  -> completion/retry/DLQ state + immutable attempts
  -> tenant webhook deliveries -> bounded HTTP delivery executor
```

PostgreSQL is the durable source of truth. Redis Streams provides distributed work distribution and pending-message recovery; Redis is not used as the authoritative job store. The transactional outbox prevents accepted jobs from being lost when Redis is unavailable.

Workers claim queued jobs with conditional updates and acknowledge Redis messages only after durable state transitions. Retry state is persisted with `next_retry_at`; no worker sleeps for backoff. Dead jobs remain queryable and replay is explicit.

Webhook delivery rows are created in the same transaction as job completion, retry, or DLQ transitions. Delivery attempts are claimed using worker ownership and recovered after a configurable lease. HTTP redirects are disabled and destinations are validated against resolved private/local IP ranges.

Security boundaries are: API-key authentication, tenant derivation from the security context, tenant-qualified repository queries, encrypted webhook secret storage, HMAC signatures, and Redis-backed rate limiting. Prometheus is optional and can be exposed publicly only for a deliberate local monitoring profile.

Observability uses Micrometer counters, gauges, timers, Spring HTTP server metrics, correlation IDs, and an optional Prometheus/Grafana profile. Metric labels intentionally avoid tenant IDs, job IDs, URLs, API keys, and other unbounded values.
