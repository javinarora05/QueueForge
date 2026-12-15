# QueueForge Milestone 4 — Idempotency, API Security, Tenant Isolation, and Rate Limiting

## Authentication flow

Business endpoints require an API key in either `X-API-Key` or `Authorization: Bearer <key>`. QueueForge generates 32 random bytes using `SecureRandom`, prefixes the display value with `qf_live_`, and stores only a SHA-256 hash. The raw key is returned only in the create/bootstrap response and is never included in logs or normal list responses.

The security filter validates status and expiry, updates `last_used_at`, and places only the tenant ID and API-key ID in the Spring Security context. Controllers never accept tenant IDs from request bodies or query parameters.

## Bootstrap

Set a local-only token in `.env`:

```text
QUEUEFORGE_BOOTSTRAP_TOKEN=replace-this-before-starting
```

Create the first tenant and key once:

```powershell
Invoke-RestMethod -Method Post http://localhost:8080/api/v1/bootstrap `
  -Headers @{ 'X-Bootstrap-Token' = 'replace-this-before-starting' } `
  -ContentType 'application/json' `
  -Body '{"tenantName":"local-development"}'
```

Bootstrap is disabled after the first API key exists. Keep the returned `rawKey` private.

## Idempotency

`POST /api/v1/jobs` accepts `Idempotency-Key`. The validated request is canonicalized: object fields are recursively sorted, array order is preserved, defaults are materialized, and the result is hashed with SHA-256.

The `(tenant_id, key_value)` database constraint is authoritative. The job, outbox event, and idempotency record are written in one transaction. A duplicate matching request returns the original job with `200 OK` and `Idempotent-Replay: true`; the first request returns `202 Accepted`. Reusing a key with a different hash returns `409 Conflict`.

Records are retained for 24 hours by default and cleaned by a scheduled database delete. Configure `QUEUEFORGE_IDEMPOTENCY_RETENTION` when a longer replay window is needed.

Example:

```powershell
$headers = @{ 'X-API-Key' = '<api-key>'; 'Idempotency-Key' = 'client-order-123' }
$body = '{"type":"SEND_EMAIL","payload":{"to":"demo@example.com"}}'
Invoke-RestMethod -Method Post http://localhost:8080/api/v1/jobs -Headers $headers -ContentType 'application/json' -Body $body
Invoke-RestMethod -Method Post http://localhost:8080/api/v1/jobs -Headers $headers -ContentType 'application/json' -Body $body
```

## Tenant isolation

Migration V4 adds tenants and assigns existing jobs to a deterministic `legacy-default` tenant. New jobs store the authenticated tenant ID. Repository queries for lists, details, attempts, DLQ records, replay, cancellation, API keys, and idempotency records are tenant-scoped. A resource owned by another tenant is represented as not found rather than leaking ownership.

## Rate limiting

Authenticated requests use an atomic Redis Lua fixed-window counter keyed by tenant and API-key ID. Defaults are 100 requests per 60 seconds. Responses include `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset`, and `Retry-After` on `429`.

Redis is fail-closed by default: if the limiter is unavailable, the API returns `503` rather than silently bypassing protection. Set `QUEUEFORGE_RATE_LIMIT_FAIL_OPEN=true` only for a deliberate local-development tradeoff.

Configure `QUEUEFORGE_RATE_LIMIT_REQUESTS_PER_WINDOW` and `QUEUEFORGE_RATE_LIMIT_WINDOW_SECONDS` as needed.

## API-key endpoints

- `POST /api/v1/api-keys` — create a key; raw secret returned once
- `GET /api/v1/api-keys` — list safe metadata
- `DELETE /api/v1/api-keys/{keyId}` — revoke an owned key
- `GET /api/v1/dlq` — list tenant-owned dead jobs
- `POST /api/v1/dlq/{jobId}/replay` — replay an owned dead job

## Frontend

The new Vite dashboard is available at `http://localhost:5173`. It keeps the entered API key in memory only, displays a newly created secret once, supports copy/revoke actions, and surfaces rate-limit exhaustion without automatic retry loops.

## Known limitations

- API keys are tenant credentials, not user/role credentials; an administrative role model is deferred.
- The fixed-window limiter is atomic and distributed but does not provide token-bucket smoothing.
- Idempotency cleanup is time-based and should be sized to the client retry window.
- Browser authentication is intentionally memory-only in the demo dashboard.
