# QueueForge (Relay) Demo Runbook

> **Verification status (M12):** Backend compilation, packaging (`mvn package -DskipTests`), all 22 unit tests, `frontend` (`npm ci` + `npm run build`), and `docker compose config --quiet` are **verified working**. Live PostgreSQL/Redis/Flyway/Testcontainers/Compose runtime and end-to-end execution remain **blocked** on this machine until Docker Desktop is started. Follow the startup steps below on a machine with Docker Desktop running.

## 1. Project overview

QueueForge is an asynchronous job queue and webhook delivery engine built with Java 21, Spring Boot 3.5, PostgreSQL 17, Redis 7 Streams, Flyway, and React 19 / Vite 7. It decouples HTTP request latency from background execution while preserving durable acceptance, persistent retries, dead-letter queue (DLQ) recovery, tenant isolation, idempotency, rate limiting, and signed webhook delivery.

## 2. Architecture explanation

- **PostgreSQL (source of truth):** Stores `jobs`, `outbox_events`, `job_attempts`, `tenants`, `api_keys`, `idempotency_records`, `webhook_endpoints`, `webhook_deliveries`, `webhook_delivery_attempts`, and `webhook_replay_audits` (Flyway `V1`–`V7`).
- **Transactional Outbox:** `POST /api/v1/jobs` writes the job, outbox event, and optional idempotency record in a single PostgreSQL transaction. `OutboxDispatcher` polls every `1000 ms` (`QUEUEFORGE_OUTBOX_POLL_DELAY_MS`) and publishes to Redis Streams.
- **Redis Streams & Workers:** `OutboxDispatcher` writes to stream `queueforge:jobs`. `JobConsumer` reads via consumer group `queueforge-workers` with `QUEUEFORGE_WORKER_CONCURRENCY=3`. Workers conditionally claim jobs (`QUEUED -> PROCESSING`) with a UUID lease token and `30s` lease (`QUEUEFORGE_WORKER_CLAIM_IDLE_TIME`), renewing the lease every ~1/3 of the lease duration.
- **Retry & DLQ:** Failures schedule `RETRY_SCHEDULED` with persisted `next_retry_at` (default 5 attempts, `2s` initial delay, `2.0x` multiplier, `5m` max, `20%` jitter). Exhausted or permanent failures transition to `DEAD` and can be replayed via `/api/v1/dlq/{id}/replay`.
- **Webhooks:** `WebhookDeliveryWorker` signs payloads with `X-QueueForge-Event`, `X-QueueForge-Delivery`, `X-QueueForge-Timestamp`, and `X-QueueForge-Signature` (`HMAC-SHA256`), disables HTTP redirects, and validates URLs via `SsrfProtection`.

## 3. Prerequisites

- **Java:** JDK 21 (`JAVA_HOME` pointing to JDK 21 and `%JAVA_HOME%\bin` first on `PATH`)
- **Maven:** 3.9+ (verified with 3.10.3)
- **Node.js & npm:** Node 20+ / npm 10+ (verified with Node v26.13.1 / npm 11.20.0)
- **Docker Desktop:** Running Linux container engine + Docker Compose v2

## 4. Environment setup (Windows PowerShell)

Ensure `java` resolves to JDK 21 in the current PowerShell session:
```powershell
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
java -version
javac -version
mvn -version
```

Create `.env` from `.env.example` if not already present:
```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

Verify Docker Desktop is running and Compose config is valid:
```powershell
docker info
docker compose config --quiet
```

## 5. Starting PostgreSQL, Redis, Backend, and Frontend

### Option A — Full stack via Docker Compose
```powershell
docker compose up --build -d
```
Optional Prometheus + Grafana monitoring profile:
```powershell
docker compose --profile monitoring up --build -d
```
Check container health:
```powershell
docker compose ps
```

### Option B — Dependencies in Docker, Backend/Frontend locally
```powershell
docker compose up -d postgres redis

# Terminal 1: Backend (local profile)
cd backend
mvn spring-boot:run

# Terminal 2: Frontend
cd frontend
npm ci
npm run dev
```

Default URLs:
- Backend API: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Health / Readiness: `http://localhost:8080/actuator/health` and `http://localhost:8080/actuator/health/readiness`
- Frontend UI: `http://localhost:5173`
- Prometheus / Grafana (monitoring profile): `http://localhost:9090` / `http://localhost:3000`

## 6. Database migration verification

Flyway runs `V1` through `V7` automatically on backend startup (`spring.flyway.enabled=true`, `spring.jpa.hibernate.ddl-auto=validate`). Verify applied migrations in PostgreSQL:
```powershell
docker compose exec postgres psql -U queueforge -d queueforge -c "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
```

## 7. API authentication setup

Bootstrap a local tenant and capture the one-time raw API key:
```powershell
$bootstrap = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/bootstrap" `
  -ContentType "application/json" `
  -Body '{"tenantName":"local-demo"}'

$API_KEY = $bootstrap.apiKey.rawKey
```
*(If `QUEUEFORGE_BOOTSTRAP_TOKEN` is set, include `-Headers @{ "X-Bootstrap-Token" = "<token>" }`.)*

## 8. Step-by-step demo instructions

### 8.1 Submit an asynchronous job
```powershell
$headers = @{ "X-API-Key" = $API_KEY; "Content-Type" = "application/json" }
$job = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/jobs" `
  -Headers $headers `
  -Body '{"type":"SEND_EMAIL","payload":{"to":"demo@example.com"},"maxAttempts":5}'
$JOB_ID = $job.id
$job
```

### 8.2 Demonstrate idempotency
```powershell
$idemHeaders = @{ "X-API-Key" = $API_KEY; "Idempotency-Key" = "demo-order-001"; "Content-Type" = "application/json" }
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/jobs" -Headers $idemHeaders -Body '{"type":"GENERATE_REPORT","payload":{"report":"daily"}}'
curl.exe -i -X POST http://localhost:8080/api/v1/jobs -H "X-API-Key: $API_KEY" -H "Idempotency-Key: demo-order-001" -H "Content-Type: application/json" -d '{"type":"GENERATE_REPORT","payload":{"report":"daily"}}'
```
The second call returns the original job with header `Idempotent-Replay: true`. Sending a different payload with the same key returns `409 Conflict`.

## 9. Expected API responses

- `POST /api/v1/jobs`: `202 Accepted` with `{ "id": "<uuid>", "status": "QUEUED", "type": "SEND_EMAIL", "attempts": 0, "maxAttempts": 5, ... }`.
- `GET /api/v1/jobs/{id}`: `200 OK` transitioning from `QUEUED` -> `PROCESSING` -> `COMPLETED`.
- `GET /api/v1/jobs/{id}/attempts`: `200 OK` listing append-only attempt rows with `workerId`, `startedAt`, `finishedAt`, and outcome.
- `429 Too Many Requests`: Returned when Redis rate limit (`100` requests / `60s` default) is exceeded, with `X-RateLimit-*` and `Retry-After` headers.

## 10. Inspecting jobs, Redis Streams, and database records

```powershell
# API inspection
Invoke-RestMethod -Headers @{ "X-API-Key" = $API_KEY } -Uri "http://localhost:8080/api/v1/jobs/$JOB_ID"
Invoke-RestMethod -Headers @{ "X-API-Key" = $API_KEY } -Uri "http://localhost:8080/api/v1/jobs/$JOB_ID/attempts"
Invoke-RestMethod -Headers @{ "X-API-Key" = $API_KEY } -Uri "http://localhost:8080/api/v1/queue/stats"
Invoke-RestMethod -Headers @{ "X-API-Key" = $API_KEY } -Uri "http://localhost:8080/api/v1/workers"

# PostgreSQL inspection
docker compose exec postgres psql -U queueforge -d queueforge -c "SELECT id, type, status, attempts, lease_token, lease_expires_at FROM jobs ORDER BY created_at DESC LIMIT 10;"
docker compose exec postgres psql -U queueforge -d queueforge -c "SELECT id, event_type, status, retry_count FROM outbox_events ORDER BY created_at DESC LIMIT 10;"

# Redis Streams inspection
docker compose exec redis redis-cli XINFO STREAM queueforge:jobs
docker compose exec redis redis-cli XINFO GROUPS queueforge:jobs
```

## 11. Demonstrating retry and DLQ behavior

1. **Transient retry:** Submit a job with `"simulateFailure":"transient"` in `payload`:
   ```powershell
   $retryJob = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/jobs" -Headers $headers `
     -Body '{"type":"SEND_EMAIL","payload":{"to":"demo@example.com","simulateFailure":"transient"},"maxAttempts":3}'
   ```
   Inspect `GET /api/v1/jobs/$($retryJob.id)` to observe `RETRY_SCHEDULED` and `nextRetryAt`.
2. **Permanent failure & DLQ replay:** Submit `SEND_EMAIL` without `to` (missing required field triggers `PermanentJobException`):
   ```powershell
   $deadJob = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/jobs" -Headers $headers `
     -Body '{"type":"SEND_EMAIL","payload":{},"maxAttempts":1}'
   ```
   List DLQ and replay:
   ```powershell
   Invoke-RestMethod -Headers @{ "X-API-Key" = $API_KEY } -Uri "http://localhost:8080/api/v1/dlq"
   Invoke-RestMethod -Method Post -Headers @{ "X-API-Key" = $API_KEY } -Uri "http://localhost:8080/api/v1/dlq/$($deadJob.id)/replay"
   ```

## 12. Demonstrating webhook delivery and replay

1. Register a local receiver (SSRF protection blocks loopback/private IPs; in local Docker demos use a non-loopback test receiver or test endpoint as permitted by your network):
   ```powershell
   $webhook = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/webhooks" -Headers $headers `
     -Body '{"name":"demo-receiver","targetUrl":"https://example.com/webhook","secret":"local-demo-secret","subscribedEvents":["job.completed"],"active":true,"maxAttempts":5}'
   $ENDPOINT_ID = $webhook.id
   ```
2. Trigger a test delivery and inspect deliveries:
   ```powershell
   Invoke-RestMethod -Method Post -Headers @{ "X-API-Key" = $API_KEY } -Uri "http://localhost:8080/api/v1/webhooks/$ENDPOINT_ID/test"
   $deliveries = Invoke-RestMethod -Headers @{ "X-API-Key" = $API_KEY } -Uri "http://localhost:8080/api/v1/webhooks/$ENDPOINT_ID/deliveries"
   ```
3. Verify HMAC signature on the receiver using `HMAC-SHA256(secret, "<X-QueueForge-Timestamp>.<rawBody>")` against `X-QueueForge-Signature`.
4. Replay a failed delivery (creates a `webhook_replay_audits` row and a new delivery):
   ```powershell
   $DELIVERY_ID = $deliveries[0].id
   Invoke-RestMethod -Method Post -Headers @{ "X-API-Key" = $API_KEY } -Uri "http://localhost:8080/api/v1/webhooks/$ENDPOINT_ID/deliveries/$DELIVERY_ID/replay"
   ```

## 13. Troubleshooting common failures

- **Docker daemon not running:** `docker info` fails to connect. Start Docker Desktop and wait for the engine to initialize.
- **`java -version` shows Java 8:** Prepend `$env:JAVA_HOME\bin` to `$env:PATH`.
- **Webhook URL rejected with 400:** `SsrfProtection` rejects `localhost`, `127.0.0.1`, `169.254.x.x`, RFC 1918 private IPv4, IPv4-mapped IPv6, and ULA/link-local IPv6.
- **401 Unauthorized:** Ensure `X-API-Key` is set to the raw key returned at bootstrap/creation (only the SHA-256 hash is stored).

## 14. Cleanup instructions

Stop containers while **preserving** PostgreSQL and Redis volumes:
```powershell
docker compose down
```
*(Do not run `docker compose down -v` unless you intentionally want to wipe local database and Redis volumes.)*
