# QueueForge (Relay) Technical Interview Preparation

> **Verification context (M12):** All 22 backend unit tests, `mvn package -DskipTests`, `frontend` (`npm ci` + `npm run build`), and `docker compose config --quiet` pass. Live PostgreSQL/Redis/Testcontainers/Compose execution is currently **blocked** by a stopped Docker Desktop daemon on this machine. Answers below reflect the actual codebase and explicitly mark design considerations that are not implemented.

---

## 1. Project architecture

**Q1. What problem does QueueForge solve, and why not run work synchronously in HTTP requests?**  
Slow or unreliable downstream tasks (email, reports, webhooks) tie up web server threads, inflate p95/p99 latency, and fail when clients disconnect. QueueForge accepts work with `202 Accepted`, persists it in PostgreSQL, and processes it asynchronously with retries and DLQ recovery.  
*Follow-up:* What happens if the client needs the result? *Answer:* Clients poll `GET /api/v1/jobs/{id}` or subscribe to `job.completed` / `job.failed` webhooks.

**Q2. Why is PostgreSQL the source of truth while Redis is only the transport layer?**  
PostgreSQL provides ACID transactions, relational integrity, append-only attempt history, and durable state (`jobs`, `outbox_events`, `job_attempts`). Redis Streams (`queueforge:jobs`) provides fast consumer-group fan-out. If Redis restarts or loses unpersisted data, PostgreSQL still holds every job and outbox row for recovery.  
*Follow-up:* What if Redis is completely empty after a data loss? *Answer:* `OutboxDispatcher` and expired-lease recovery can re-drive durable PostgreSQL state once Redis is back.

**Q3. Walk through the lifecycle of a job from `POST /api/v1/jobs` to `COMPLETED`.**  
1) `ApiKeyAuthenticationFilter` validates `X-API-Key` (SHA-256 hash) and sets tenant context. 2) `RateLimitFilter` checks Redis Lua rate limit. 3) `JobSubmissionWriter` atomically inserts `Job`, `OutboxEvent`, and optional `IdempotencyRecord` in one DB transaction. 4) `OutboxDispatcher` polls every `1000 ms` and `XADD`s the job ID to `queueforge:jobs`. 5) `JobConsumer` (`queueforge-workers`) delivers to a worker, which conditionally claims (`QUEUED -> PROCESSING`), renews its lease, runs the `JobHandler`, and conditionally marks `COMPLETED`, then `XACK`s Redis.

**Q4. How is multi-tenancy enforced across the API?**  
Tenant identity is derived exclusively from the authenticated `X-API-Key` security context, never from request bodies. Repository queries and controllers (`JobController`, `DlqController`, `WebhookController`, `ApiKeyController`) scope reads, writes, cancels, and replays by `tenantId`.

---

## 2. Java and Spring Boot

**Q5. Why `spring.jpa.open-in-view=false` in `application.yml`?**  
Disabling Open Session in View prevents lazy-loading queries during JSON serialization in controllers, keeping database connections short-lived and avoiding hidden N+1 queries on HTTP threads.

**Q6. Why `spring.jpa.hibernate.ddl-auto=validate` instead of `update`?**  
Flyway (`V1`–`V7`) is the sole owner of schema changes. `ddl-auto=validate` verifies JPA entities match the Flyway schema at startup without risking destructive or undocumented schema mutations.

**Q7. How does QueueForge protect production deployments from placeholder secrets?**  
`SecretConfigurationValidator` runs at `@PostConstruct`. When `queueforge.environment=production`, it rejects missing, short (`<16` chars DB password, `<32` UTF-8 bytes webhook key), or known placeholder values (`change-me-locally`, `change-me-in-production`, etc.) and fails startup.

**Q8. How are bounded concurrency and graceful shutdown handled?**  
`JobConsumer` uses a bounded worker executor (`queueforge.worker.concurrency=3`) and `WebhookDeliveryWorker` uses a bounded executor (`queueforge.webhook.concurrency=4`) with explicit admission tracking (`ConcurrentHashMap.newKeySet()`) so saturated executors reject new submissions cleanly while leaving rows durable in PostgreSQL.

---

## 3. PostgreSQL and transactions

**Q9. How does conditional claiming prevent two workers from executing the same job?**  
`JobService.claim(jobId, workerId)` executes a conditional `UPDATE` requiring `status = 'QUEUED'` (or expired lease during recovery) and sets `status = 'PROCESSING'`, `lease_token = <uuid>`, and `lease_expires_at`. Only one worker gets `1` updated row; duplicates get `0` and return `ExecutionResult.SKIPPED`.

**Q10. Why store `job_attempts` as an append-only table instead of overwriting columns on `jobs`?**  
An append-only `job_attempts` table preserves the full forensic history—which worker ran each attempt, when it started/finished, and the exact error—which is essential for debugging flaky jobs and DLQ triage.

**Q11. How does `WebhookService.replay` prevent concurrent replay races?**  
Migration `V7` and `WebhookService` use a pessimistic row lock on the original delivery row (`FAILED` check) and record a `webhook_replay_audits` row (tenant, original delivery, new delivery, API-key actor, timestamp, outcome) so two concurrent replay requests cannot both spawn duplicate replay deliveries.

**Q12. What HikariCP settings are configured and why?**  
`maximum-pool-size=15`, `minimum-idle=3`, `connection-timeout=2000 ms`, `max-lifetime=1800000 ms`. Short connection timeouts fail fast under DB saturation rather than piling up threads indefinitely.

---

## 4. Redis Streams and consumer groups

**Q13. Why Redis Streams instead of a simple Redis `LIST` (`LPUSH`/`BRPOP`) or Pub/Sub?**  
Pub/Sub is fire-and-forget (offline consumers miss messages). A simple `LIST` loses an item if a consumer crashes right after `BRPOP`. Redis Streams (`XREADGROUP` + `XACK`) maintain a Pending Entries List (PEL) per consumer group (`queueforge-workers`), allowing crashed consumers' unacknowledged messages to be inspected (`XPENDING`) and reclaimed (`XCLAIM`).  
*Follow-up:* Does Redis Streams alone guarantee once-only execution? *Answer:* No—`XCLAIM` can redeliver a message, so PostgreSQL conditional claims and lease tokens enforce single-owner durable transitions.

**Q14. When does `JobConsumer` acknowledge (`XACK`) a Redis Stream message?**  
Only after `JobExecutionService.execute(...)` returns `DURABLY_FINISHED` or `SKIPPED`. If execution fails before a durable DB outcome or returns `NOT_DURABLE` (lease lost), the message is not acknowledged so it can be recovered.

**Q15. How does `JobConsumer` recover pending Redis messages from crashed workers?**  
A scheduled recovery task (`recovery-interval-ms=10000`) inspects pending entries idle longer than `claim-idle-time` (`30s`) and calls `opsForStream().claim(...)` with a `recovery-<instanceId>` consumer identity, then re-runs `processRecord`.

---

## 5. Distributed systems

**Q16. Explain at-least-once vs. exactly-once delivery in QueueForge.**  
QueueForge provides **at-least-once** delivery for jobs, outbox publication, Redis Stream consumption, and webhook HTTP calls. True end-to-end exactly-once external side effects are impossible across independent external systems without distributed 2PC. QueueForge guarantees *durable state safety* (no lost jobs, no stale-worker DB corruption), while external handlers and webhook receivers must be idempotent.

**Q17. What happens when a worker crashes mid-job?**  
The worker stops renewing its `lease_token`, and its Redis Stream message remains unacknowledged in the PEL. After `lease_expires_at` (`30s` default) passes, recovery reclaims the pending message / expired-lease job, assigns a new `lease_token`, and another worker executes it.

**Q18. How do lease tokens prevent stale workers from completing jobs?**  
Every `claim` writes a fresh UUID `lease_token` and `lease_expires_at`. `JobExecutionService` schedules a heartbeat renewal every `leaseDuration / 3` (`~10s`). Completion, retry, and dead-letter updates in PostgreSQL check `status = 'PROCESSING' AND worker_id = :workerId AND lease_token = :leaseToken AND lease_expires_at > :now`. If a slow/paused worker wakes up after another worker reclaimed the job, its `lease_token` no longer matches, the DB update affects `0` rows, and `ExecutionResult.NOT_DURABLE` is returned.  
*Follow-up:* Can a lease token undo an external HTTP call the stale worker already made? *Answer:* No—that is a documented limitation in `docs/KNOWN_LIMITATIONS.md`; downstream systems must use idempotency keys or fencing.

**Q19. What happens if lease renewal itself fails (e.g., transient DB error)?**  
`JobExecutionService.scheduleRenewal` catches `RuntimeException` or `false` from `renewLease`, sets `leaseLost.set(true)`, and skips calling `jobService.complete(...)` when the handler finishes, preventing the worker from attempting finalization.

---

## 6. Outbox pattern

**Q20. Why use the transactional outbox pattern instead of publishing to Redis right after `jobRepository.save()`?**  
If the app saves to PostgreSQL and then crashes before `XADD` to Redis, the job is stranded in `QUEUED` forever. Conversely, publishing to Redis before DB commit can deliver a message for a transaction that rolls back. Writing `Job` + `OutboxEvent` in one ACID transaction guarantees atomicity.

**Q21. What happens if `OutboxDispatcher` publishes to Redis and crashes before marking the outbox row `PUBLISHED`?**  
On restart, `OutboxDispatcher` publishes the row again (duplicate outbox publication). Because `JobConsumer` uses conditional DB claiming (`QUEUED -> PROCESSING`), the second delivery finds the job already claimed/completed and safely skips it.

**Q22. How does `OutboxDispatcher` handle Redis outages?**  
If `XADD` fails, the outbox row remains unpublished in PostgreSQL with incremented retry metadata and is retried on subsequent `poll-delay-ms` (`1000 ms`) ticks once Redis recovers.

---

## 7. Retry mechanisms and DLQ

**Q23. Why persist `next_retry_at` in PostgreSQL instead of calling `Thread.sleep()` in a worker?**  
Sleeping in a worker blocks a scarce executor thread for seconds or minutes and loses the retry schedule if the process restarts. Persisting `next_retry_at` frees the worker immediately and survives restarts.

**Q24. Why do retries need exponential backoff and jitter?**  
Fixed-interval retries hammer a struggling downstream dependency (thundering herd). Exponential backoff (`2s * 2.0^attempt`, capped at `5m`) gives dependencies time to recover, and `20%` jitter spreads synchronized retries across time.

**Q25. How does QueueForge distinguish transient vs. permanent failures?**  
`PermanentJobException` (e.g., unknown job type or missing required payload like `SEND_EMAIL` without `to`) bypasses retries and transitions directly to `DEAD`. Other exceptions schedule `RETRY_SCHEDULED` until `attempts >= maxAttempts`, at which point they move to `DEAD`.

**Q26. How does DLQ replay work safely?**  
`POST /api/v1/dlq/{id}/replay` is tenant-scoped, verifies the job is `DEAD`, resets it to `QUEUED` (creating a new outbox event), and preserves previous `job_attempts` history.

---

## 8. Idempotency and concurrency

**Q27. How are concurrent `POST /api/v1/jobs` requests with the same `Idempotency-Key` handled?**  
`idempotency_records` has a database uniqueness constraint on `(tenant_id, idempotency_key)`. Concurrent identical requests race at the DB constraint: one inserts and commits the job; the loser catches the constraint violation, looks up the existing record, verifies the canonical SHA-256 request hash, and returns the original job with `Idempotent-Replay: true`.

**Q28. What happens if a client reuses an `Idempotency-Key` with a different payload?**  
`RequestHashService` detects the canonical request hash mismatch and returns `409 Conflict`, preventing silent data corruption.

**Q29. How are idempotency records cleaned up?**  
Configured with `queueforge.idempotency.retention=24h` and `cleanup-interval-ms=3600000` (1 hour) so the table does not grow unbounded.

**Q30. How does rate limiting work across multiple API instances?**  
`RateLimitService` executes an atomic Redis Lua script (`INCR` + `EXPIRE`) per tenant/API key window (`100` requests / `60s` default). Because Redis is shared, all API instances enforce a single distributed counter. `RateLimitFilter` returns `429 Too Many Requests` with `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset`, and `Retry-After`.

**Q31. What happens to rate limiting if Redis is unavailable?**  
Controlled by `queueforge.rate-limit.fail-open` (default `false`): when `false`, `RateLimitFilter` returns `503 Service Unavailable` rather than allowing unthrottled traffic.

---

## 9. Webhook security

**Q32. How are webhook secrets stored and used?**  
Tenant webhook secrets are encrypted at rest using AES-GCM (`WebhookSecretCrypto`) with `QUEUEFORGE_WEBHOOK_ENCRYPTION_KEY` and decrypted in memory only when signing an outbound delivery.

**Q33. How are webhook signatures computed and verified?**  
`WebhookDeliveryWorker` sends `X-QueueForge-Event`, `X-QueueForge-Delivery`, `X-QueueForge-Timestamp`, and `X-QueueForge-Signature`. The signature is `HMAC-SHA256` over `<timestamp>.<rawBody>` using the endpoint's secret. Receivers verify the HMAC in constant time and reject stale timestamps to prevent replay attacks.

**Q34. How can SSRF attacks happen in a webhook system, and what does `SsrfProtection` block?**  
An attacker registers a webhook URL pointing to `http://127.0.0.1:8080`, `http://169.254.169.254/latest/meta-data/`, or internal RFC 1918 services, tricking the backend into probing internal infrastructure. `SsrfProtection` enforces HTTP/HTTPS, no userinfo, valid port, resolves DNS, and rejects loopback, link-local, site-local, multicast, RFC 1918 (`10/8`, `172.16/12`, `192.168/16`), CGNAT (`100.64/10`), IPv6 ULA (`fc00::/7`) / link-local (`fe80::/10`), and IPv4-mapped IPv6 (`::ffff:0:0/96`) private/reserved addresses. `WebhookDeliveryWorker` also disables HTTP redirects (`HttpClient.Redirect.NEVER`) and revalidates the URL immediately before sending.

**Q35. Does `SsrfProtection` completely eliminate DNS rebinding?**  
No. Application-level DNS validation narrows the race window by revalidating immediately before `HttpClient.send`, but `java.net.http.HttpClient` performs its own socket connection/DNS lookup. As documented in `KNOWN_LIMITATIONS.md`, production deployments still require network-level egress firewalling/allowlisting. *(Design consideration: pinning the resolved `InetAddress` in a custom socket/DNS resolver while preserving TLS SNI/hostname verification.)*

**Q36. How are duplicate external side effects prevented in webhook delivery?**  
QueueForge does **not** prevent duplicate HTTP deliveries on network timeouts or worker restarts (delivery is at-least-once). Instead, every delivery includes a stable `X-QueueForge-Delivery` UUID so receivers can deduplicate idempotently.

---

## 10. Docker and observability

**Q37. How does `docker-compose.yml` ensure startup ordering and health?**  
`postgres` (`pg_isready`) and `redis` (`redis-cli ping`) define healthchecks; `backend` uses `depends_on` with `condition: service_healthy` and exposes `/actuator/health/liveness` and `/actuator/health/readiness` (including `readinessState`, `db`, `redis`, and `worker`).

**Q38. Why does QueueForge avoid putting `tenantId`, `jobId`, or URLs into Prometheus metric labels?**  
High-cardinality labels cause Prometheus time-series explosion and OOMs. QueueForge keeps metric labels bounded (e.g., job type, outcome) and configures SLO histogram buckets on `relay.job.execution.duration`, `relay.webhook.delivery.duration`, and `http.server.requests`.

**Q39. How are logs correlated across API and worker threads?**  
Structured logging includes correlation/trace identifiers (`jobId`, `workerId`, `deliveryId`) so a single job's lifecycle can be traced from HTTP acceptance through outbox dispatch to worker execution.

---

## 11. Testing and performance

**Q40. What is currently tested and verified vs. blocked?**  
**Verified passing (M12):** 22 unit tests across `ApiKeyServiceTest`, `SecretConfigurationValidatorTest`, `RequestHashServiceTest`, `RetryPolicyTest`, `RetryServiceTest`, `WebhookDeliveryWorkerPressureTest`, `WebhookSecretCryptoTest`, `WebhookSecurityTest`, `JobExecutionServiceLeaseTest`, and `JobExecutionServiceTest`, plus `mvn package -DskipTests`, `frontend` (`npm ci` + `npm run build`), and `docker compose config --quiet`.  
**Blocked:** `RedisStreamIntegrationTest`, `RateLimitIntegrationTest`, live Flyway/PostgreSQL/Redis checks, and `ops/k6` load benchmarks require a running Docker daemon.

**Q41. How would you benchmark QueueForge without fabricating numbers?**  
Start the monitoring profile (`docker compose --profile monitoring up --build -d`), run `ops/k6` scripts against local endpoints, and record p50/p95/p99 `http.server.requests` and `relay.job.execution.duration` from `/actuator/metrics` or Prometheus alongside PostgreSQL/Redis resource usage.

**Q42. What happens under webhook executor saturation?**  
`WebhookDeliveryWorkerPressureTest` verifies that when the bounded webhook executor (`concurrency=4`) is saturated, `WebhookDeliveryWorker` catches `RejectedExecutionException`, removes the in-memory admission marker, and leaves the `WebhookDelivery` row durable in PostgreSQL for a later poll.
