# QueueForge load tests

These scenarios require a running local stack and a real tenant API key. They do not create credentials or use external services.

```powershell
k6 run --env BASE_URL=http://localhost:8080 --env API_KEY=<api-key> scripts/load/k6/relay.js
```

The script submits idempotent `GENERATE_REPORT` jobs and exercises the authenticated metrics endpoint until rate limiting is observed. For worker throughput, inspect `/api/v1/queue/stats`, `/api/v1/metrics`, Prometheus, and the database after the run. Record the actual k6 summary in `docs/BENCHMARK_RESULTS.md`; no results are pre-populated.
