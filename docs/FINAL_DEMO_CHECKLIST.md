# QueueForge final demo checklist

Use this checklist only on a machine with Java 21, Docker Engine, PostgreSQL, Redis, Node/npm, and a local webhook receiver.

| Step | Expected evidence | Status in this workspace |
|---|---|---|
| Start core Compose stack | Healthy postgres, redis, backend, frontend | BLOCKED: Docker daemon unavailable |
| Bootstrap tenant | One-time raw API key response | NOT RUN |
| Submit SEND_EMAIL job | 202 response, then COMPLETED | NOT RUN |
| Inspect Redis stream/group | Entry and consumer group state | NOT RUN |
| Inspect worker attempt | Worker ID, timestamps, success | NOT RUN |
| Submit transient failure | RETRY_SCHEDULED and next retry timestamp | NOT RUN |
| Exhaust permanent failure | DEAD job and attempt history | NOT RUN |
| Replay DLQ job | New processing cycle with old attempts preserved | NOT RUN |
| Register local webhook | Endpoint response without secret | NOT RUN |
| Verify HMAC delivery | Timestamp and signature match receiver calculation | NOT RUN |
| Return webhook HTTP 500 | Retry-scheduled delivery and attempt row | NOT RUN |
| Repeat idempotent request | Same job and Idempotent-Replay header | NOT RUN |
| Cross-tenant access | Resource is not disclosed | NOT RUN |
| Exceed rate limit | 429 plus rate headers and Retry-After | NOT RUN |
| Inspect metrics | Values change from real activity | NOT RUN |
| Open Grafana | Prometheus-backed panels | NOT RUN |
| Stop and restart worker | Pending/stale work recovers | NOT RUN |

## Safe commands

~~~powershell
Copy-Item .env.example .env
docker compose up --build
docker compose exec redis redis-cli XLEN queueforge:jobs
docker compose exec redis redis-cli XPENDING queueforge:jobs queueforge-workers
~~~

Use docs/API_EXAMPLES.md for request bodies. Use only the local mock handler and local receiver. Never put a real secret in screenshots or terminal recordings.

