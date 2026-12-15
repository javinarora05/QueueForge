# QueueForge Five-Minute Portfolio Demo Script

> **Honest verification note (M12):** Compilation, packaging, all 22 unit tests, frontend build, and Docker Compose manifest validation are verified. Live PostgreSQL/Redis/Compose execution is **blocked** when Docker Desktop is stopped. If running live without Docker, walk through the Swagger contract, code paths, and unit tests rather than claiming live runtime behavior.

## 0:00–0:30 — Problem statement
- **What I should show on screen:** `README.md` architecture overview (or the React console header at `http://localhost:5173`).
- **What I should say:** "Web APIs shouldn't block HTTP threads on slow or unreliable work like sending emails, generating reports, or calling third-party webhooks. QueueForge is a durable background job queue and webhook delivery engine that accepts work immediately with `202 Accepted`, guarantees persistence in PostgreSQL, and processes work asynchronously with retries, DLQ recovery, and signed webhooks—with explicit at-least-once semantics."
- **What technical concept it demonstrates:** Decoupling request latency from background execution and setting honest delivery-semantics expectations (at-least-once vs. exactly-once).

## 0:30–1:15 — Architecture
- **What I should show on screen:** `README.md` Mermaid architecture diagram (or `docs/ARCHITECTURE.md`) and `docker-compose.yml`.
- **What I should say:** "PostgreSQL is the single source of truth; Redis is only the fast distribution and coordination layer. When a job arrives, we write the job, an outbox event, and any idempotency record in a single PostgreSQL transaction. The `OutboxDispatcher` publishes to the `queueforge:jobs` Redis Stream, and our `queueforge-workers` consumer group distributes work to concurrent workers that conditionally claim rows in Postgres using a lease token."
- **What technical concept it demonstrates:** Transactional Outbox pattern, separation of durable state (PostgreSQL) from ephemeral queue transport (Redis Streams), and consumer-group work distribution.

## 1:15–2:00 — Submit a job through the API
- **What I should show on screen:** PowerShell terminal (or Swagger UI at `/swagger-ui.html`) calling `POST /api/v1/jobs` with `X-API-Key` and `Idempotency-Key`, showing `202 Accepted`, then repeating the call to show `Idempotent-Replay: true`.
- **What I should say:** "I authenticate with a tenant-scoped `X-API-Key`—only the SHA-256 hash is stored—and submit a `SEND_EMAIL` job. Notice the immediate `202 Accepted`. If a client retries the same request with the same `Idempotency-Key`, a PostgreSQL unique constraint and canonical request hash return the original job with `Idempotent-Replay: true`, or `409 Conflict` if the payload changed."
- **What technical concept it demonstrates:** Asynchronous API acceptance, SHA-256 API-key authentication, tenant isolation, and database-backed idempotency.

## 2:00–2:45 — Show background processing
- **What I should show on screen:** `GET /api/v1/jobs/{id}`, `GET /api/v1/jobs/{id}/attempts`, and `GET /api/v1/workers` (or PostgreSQL `jobs` / `job_attempts` tables). *(If Docker is stopped, show `JobExecutionService.java` and `JobExecutionServiceLeaseTest.java`.)*
- **What I should say:** "Behind the scenes, `OutboxDispatcher` pushed the job ID to Redis Streams, a worker in `queueforge-workers` consumed it, and conditionally updated the PostgreSQL row from `QUEUED` to `PROCESSING` with a UUID `lease_token` and `lease_expires_at`. While the handler runs, a background scheduler renews the lease every third of the lease duration so a slow job isn't falsely reclaimed, and a stale worker whose lease expired is fenced out at finalization."
- **What technical concept it demonstrates:** Conditional state transitions, lease tokens and heartbeats for fencing stale workers, and append-only attempt history.

## 2:45–3:30 — Demonstrate retry and DLQ
- **What I should show on screen:** Submitting a job with `"simulateFailure":"transient"` (showing `RETRY_SCHEDULED` and `nextRetryAt`) and an invalid payload (`SEND_EMAIL` without `to`, transitioning to `DEAD`), then calling `GET /api/v1/dlq` and `POST /api/v1/dlq/{id}/replay`.
- **What I should say:** "Workers never `Thread.sleep` for backoff. Transient failures persist `next_retry_at` using exponential backoff (`2s` base, `2.0x` multiplier, `5m` cap, `20%` jitter). Permanent failures or exhausted attempts move to `DEAD` in the tenant-scoped DLQ, where an operator can inspect the immutable attempt history and explicitly replay the job."
- **What technical concept it demonstrates:** Non-blocking persistent retry scheduling, exponential backoff with jitter, and tenant-scoped dead-letter queue recovery.

## 3:30–4:15 — Demonstrate webhook delivery
- **What I should show on screen:** React `WebhookPanel` at `http://localhost:5173` (or `POST /api/v1/webhooks` + `GET /api/v1/webhooks/{id}/deliveries` + `POST .../replay`).
- **What I should say:** "For outbound notifications, tenants register webhook endpoints whose secrets are encrypted at rest with AES-GCM. Before sending, `SsrfProtection` validates and revalidates the resolved IP against loopback, private, link-local, metadata, and IPv4-mapped IPv6 ranges, and HTTP redirects are disabled. Each delivery is signed with `X-QueueForge-Timestamp` and `X-QueueForge-Signature` (`HMAC-SHA256`), tracked per attempt, and failed deliveries can be replayed with a pessimistic lock and a `webhook_replay_audits` record."
- **What technical concept it demonstrates:** Outbound webhook security (AES-GCM, HMAC-SHA256, SSRF defense in depth), bounded executor pressure handling, and audited replay.

## 4:15–5:00 — Explain reliability and engineering decisions
- **What I should show on screen:** `MonitoringPanel` / `/api/v1/metrics` (or `docs/FINAL_RELEASE_AUDIT.md` / `docs/KNOWN_LIMITATIONS.md`).
- **What I should say:** "Three key engineering decisions define Relay: first, PostgreSQL owns durable state while Redis handles fast distribution and atomic Lua rate limiting. Second, lease tokens fence stale workers at the database boundary, though I'm explicit that external side effects before lease loss still require downstream idempotency. Third, every metric uses bounded labels—no tenant IDs or job IDs in Prometheus labels—and all limitations are documented honestly in `KNOWN_LIMITATIONS.md`."
- **What technical concept it demonstrates:** Production-minded systems tradeoffs, bounded-cardinality observability, and honest engineering rigor.
