# QueueForge Operations

## Start and stop

```powershell
Copy-Item .env.example .env
docker compose up --build
docker compose down
```

Monitoring is optional:

```powershell
docker compose --profile monitoring up --build
```

For the local Prometheus container to scrape the backend, set `QUEUEFORGE_SECURITY_PROMETHEUS_PUBLIC=true` in `.env`. It defaults to `false` so metrics are not accidentally exposed by a core deployment.

The application is at `http://localhost:8080`, dashboard at `http://localhost:5173`, Prometheus at `http://localhost:9090`, and Grafana at `http://localhost:3000`.

PostgreSQL and Redis are internal Compose services by default. Their named volumes persist data across ordinary `docker compose down`; removing volumes is destructive and should be an explicit operator action.

## Health and readiness

- `/actuator/health` is the intentionally public aggregate health endpoint.
- `/actuator/health/liveness` checks process liveness.
- `/actuator/health/readiness` includes readiness state, PostgreSQL, Redis, and worker health.
- `/actuator/prometheus` is configurable and public by default only for local monitoring.

Readiness should be used by a reverse proxy or orchestrator. A worker with no registered consumers is reported unhealthy; optional Grafana/Prometheus availability does not affect application readiness.

## Troubleshooting

Inspect correlation IDs from API responses and logs. Check `/api/v1/queue/stats`, `/api/v1/workers`, `/api/v1/metrics`, Prometheus, and the DLQ endpoints. Outbox backlog indicates Redis publication trouble; Redis pending messages indicate worker or acknowledgment trouble; webhook pending rows indicate endpoint failures or rate limits.

## Recovery and data protection

PostgreSQL backups are authoritative for jobs, attempts, outbox, tenants, idempotency, and webhook history. Redis uses append-only persistence for stream recovery, but Redis loss does not remove accepted jobs because pending outbox rows remain in PostgreSQL. Keep the webhook encryption key stable and back it up through the secret-management process; changing it without re-encryption makes stored endpoint secrets unreadable.

Shutdown waits for bounded worker and webhook executors. Unacknowledged Redis messages and stale database leases are recoverable after restart. See [FAILURE_RECOVERY.md](FAILURE_RECOVERY.md) for the failure matrix.
