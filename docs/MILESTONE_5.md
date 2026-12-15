# QueueForge Milestone 5 — Webhook Delivery Engine

## Design

Webhook endpoints are tenant-owned records. Their signing secret is encrypted with AES-256-GCM using `QUEUEFORGE_WEBHOOK_ENCRYPTION_KEY`; the secret is accepted on create/update but is never returned by an API response or written to logs. The database stores ciphertext, not a hash, because delivery requires signing.

Job lifecycle events (`job.completed`, `job.retry_scheduled`, and `job.dead`) create persistent webhook deliveries for active endpoints subscribed to the event or `*`. These delivery rows are written in the same transaction as the job state transition. Test deliveries use `webhook.test`. External HTTP execution is separate, so job workers never wait on endpoint response times.

The delivery worker claims due rows with a conditional PostgreSQL update. It increments the attempt count and creates an immutable attempt row before making the request. Completion/retry/failure updates require the same worker ID, preventing an old worker from overwriting a newer owner. Stale `PROCESSING` rows are returned to the retry schedule after the configured lease.

Retries use the existing exponential-backoff policy with jitter. HTTP 408, 429, 5xx, timeouts, connection failures, and other I/O failures are retryable. Other 4xx responses are terminal failures. Redirects are disabled.

## Signatures

Each request includes:

```text
X-QueueForge-Event: job.completed
X-QueueForge-Delivery: <delivery-id>
X-QueueForge-Timestamp: <unix-seconds>
X-QueueForge-Signature: t=<timestamp>,v1=<hex-hmac>
```

The HMAC-SHA256 input is `<timestamp>.<raw-json-body>`, using the endpoint secret. Consumers should reject old timestamps, compute the HMAC with a constant-time comparison, and process the delivery ID idempotently.

## SSRF protection

Only HTTP and HTTPS URLs without user credentials are accepted. Hostnames are resolved during registration and again immediately before delivery. Loopback, private, link-local, site-local, multicast, carrier-grade NAT, and IPv6 unique-local/link-local addresses are rejected. Java HTTP redirects are disabled. DNS can still change between validation and socket connection; deployments requiring stronger isolation should send through a dedicated egress proxy or network sandbox.

## API

All endpoints require the tenant API key from Milestone 4. Resources are always looked up by authenticated tenant.

- `POST /api/v1/webhooks` — register an endpoint; the supplied secret is never returned.
- `GET /api/v1/webhooks` and `GET /api/v1/webhooks/{id}` — inspect safe endpoint metadata.
- `PUT /api/v1/webhooks/{id}` — update URL, subscriptions, status, or rotate the secret.
- `DELETE /api/v1/webhooks/{id}` — disable the endpoint.
- `POST /api/v1/webhooks/{id}/test` — enqueue an asynchronous test delivery.
- `GET /api/v1/webhooks/{id}/deliveries` — inspect delivery history.
- `GET /api/v1/webhooks/{id}/deliveries/{deliveryId}/attempts` — inspect attempts.
- `POST /api/v1/webhooks/{id}/deliveries/{deliveryId}/replay` — enqueue a separate replay delivery.

Example registration:

```bash
curl -X POST http://localhost:8080/api/v1/webhooks \
  -H 'X-API-Key: <api-key>' -H 'Content-Type: application/json' \
  -d '{"name":"orders","targetUrl":"https://example.test/hooks/orders","secret":"<retain-locally>","subscribedEvents":["job.completed","job.dead"],"maxAttempts":5}'
```

Example test enqueue:

```bash
curl -X POST http://localhost:8080/api/v1/webhooks/<endpoint-id>/test \
  -H 'X-API-Key: <api-key>'
```

## Configuration

Relevant properties are exposed through environment variables:

- `QUEUEFORGE_WEBHOOK_ENCRYPTION_KEY`
- `QUEUEFORGE_WEBHOOK_MAX_ATTEMPTS`
- `QUEUEFORGE_WEBHOOK_REQUEST_TIMEOUT`
- `QUEUEFORGE_WEBHOOK_CONCURRENCY`
- `QUEUEFORGE_WEBHOOK_STALE_AFTER`
- `QUEUEFORGE_WEBHOOK_POLL_DELAY_MS`

The encryption key must be stable across restarts and instances. Rotate it with a planned re-encryption migration; changing it without re-encrypting makes existing endpoint secrets unreadable.

## Limitations

The current implementation uses database polling rather than a separate Redis webhook stream. It provides durable claiming, concurrent execution, retries, and recovery, but very large installations should partition delivery polling or introduce a dedicated stream. Delivery response bodies are intentionally discarded to avoid storing unbounded or sensitive remote content.
