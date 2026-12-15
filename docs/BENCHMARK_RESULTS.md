# QueueForge Benchmark Results

Status: **NOT RUN in this workspace**.

The local environment did not permit Maven dependency resolution, npm dependency installation, or Docker Engine startup, so no throughput or latency numbers are claimed.

## Reproduction

1. Start the stack and create a tenant/API key using the Milestone 4 bootstrap flow.
2. Run:

```powershell
k6 run --env BASE_URL=http://localhost:8080 --env API_KEY=<api-key> scripts/load/k6/relay.js
```

3. Capture the k6 summary and record hardware, Java version, worker concurrency, retry settings, database/Redis versions, duration, request rate, p50/p95/p99 latency, error rate, jobs/sec, webhook success rate, and recovery time here.

## Results table

| Scenario | Requests/sec | Jobs/sec | Avg | p50 | p95 | p99 | Error rate | Status |
|---|---:|---:|---:|---:|---:|---:|---:|---|
| Job submission | — | — | — | — | — | — | — | NOT RUN |
| Worker throughput | — | — | — | — | — | — | — | NOT RUN |
| Failure/retry | — | — | — | — | — | — | — | NOT RUN |
| Webhook delivery | — | — | — | — | — | — | — | NOT RUN |
| Rate limiting | — | — | — | — | — | — | — | NOT RUN |
