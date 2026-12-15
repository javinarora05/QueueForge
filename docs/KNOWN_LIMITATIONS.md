# QueueForge known limitations

These are deliberate or verified limitations, not hidden failures.

## Runtime verification

Maven Central is reachable, `backend/` compiles, passes all 22 unit tests, and packages (`mvn package -DskipTests`), `frontend/` builds (`npm ci` + `npm run build`), and `docker compose config --quiet` validates cleanly. However, Docker Desktop is not running in this environment, so Testcontainers, database migrations, Compose startup, live metrics, webhook HTTP delivery, and failure-recovery tests remain **BLOCKED**.

## External side effects after lease loss

Worker leases now use expiry, renewal, and token-checked finalization. This prevents stale workers from changing durable job state after another worker reclaims the lease. It cannot undo an external side effect already performed before lease loss. External handlers must support idempotency or downstream fencing.

## Delivery semantics

Jobs, outbox publication, Redis consumption, and webhooks are at-least-once. QueueForge does not promise exactly-once external side effects. Handlers and webhook consumers must deduplicate or be idempotent.

## Secrets and deployment

Local Compose/application defaults use placeholder credentials so the stack is easy to start. The production profile now fails startup for missing, short, or known-placeholder database passwords and webhook encryption keys. A production deployment should still use a secret manager, rotate encryption keys safely, and avoid exposing operational ports publicly.

## SSRF and egress

Application URL and DNS checks reject common local/private, reserved, metadata, and IPv4-mapped targets; delivery revalidates immediately before connection and redirects are disabled. A public deployment still needs network-level egress controls because application-level DNS checks cannot remove every rebinding race.

## Webhook replay audit

A V7 replay-audit table now records original/new delivery IDs, tenant, API-key actor, timestamp, and outcome. It does not record a human-readable reason or an operator identity separate from the API key.

## Frontend coverage

The existing React application provides API-key, webhook, and monitoring panels. It does not currently provide a complete multi-route job queue, job details, DLQ, or settings experience.

## Benchmarks and screenshots

No throughput, latency, recovery-time, or success-rate figures are claimed. No runtime screenshots are committed. See docs/BENCHMARK_RESULTS.md and docs/SCREENSHOTS.md.

