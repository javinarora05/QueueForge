# QueueForge Failure and Recovery

| Failure | Expected behavior | Recovery mechanism | Verified here |
|---|---|---|---|
| Redis unavailable | Durable submissions remain persisted; HTTP submission fails if PostgreSQL transaction cannot commit, otherwise outbox remains pending | Outbox dispatcher retries publication | NOT RUN: Docker unavailable |
| Worker crash | Claimed job remains PROCESSING until its lease is stale | PostgreSQL stale-job recovery and Redis pending-message claiming | NOT RUN |
| PostgreSQL unavailable | No false durable success; database transaction fails | Client retries; Redis is not the source of truth | NOT RUN |
| Outbox publication failure | Event remains PENDING and is retried | Scheduled outbox dispatcher | NOT RUN |
| Webhook timeout | Attempt is recorded and delivery is retry scheduled | Persistent delivery scheduler with exponential backoff | NOT RUN |
| Webhook HTTP 500 | Failure is recorded and retried until max attempts | Retry policy, then FAILED delivery | NOT RUN |
| Webhook endpoint disabled | No HTTP request is sent | Claimed delivery becomes terminal failure | NOT RUN |
| Application restart | Durable jobs, retries, and deliveries remain in PostgreSQL | Schedulers and lease recovery resume work | NOT RUN |
| Rate-limit Redis outage | API returns 503 by default; optional fail-open is explicit | Configure `QUEUEFORGE_RATE_LIMIT_FAIL_OPEN` deliberately | NOT RUN |

The system provides at-least-once processing. It does not claim exactly-once execution; handlers and webhook consumers must be idempotent using job IDs or delivery IDs.
