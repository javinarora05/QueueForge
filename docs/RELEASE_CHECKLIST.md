# QueueForge Release Checklist

| Check | Status | Evidence / notes |
|---|---|---|
| Backend unit tests | BLOCKED | Maven parent/dependency resolution unavailable in this environment |
| Backend integration tests | BLOCKED | Requires Maven dependencies, PostgreSQL, Redis, and Testcontainers/Docker |
| Frontend production build | BLOCKED | npm dependencies/Vite not installed |
| Clean database migrations | NOT RUN | V1–V6 statically reviewed; runtime database unavailable |
| Existing-data migration | NOT RUN | V4–V6 reviewed; no destructive historical migration edits |
| Docker Compose core config | PASS | `docker compose config` succeeded |
| Docker Compose monitoring config | PASS | `docker compose --profile monitoring config` succeeded |
| Docker image build/startup | BLOCKED | Docker daemon unavailable |
| Redis recovery | NOT RUN | Recovery code inspected; runtime failure injection unavailable |
| Worker recovery | NOT RUN | Lease/pending-message paths inspected; runtime unavailable |
| Retry/DLQ | NOT RUN | Existing unit tests present; not executed |
| Idempotency | NOT RUN | Hash/API tests present; not executed |
| Tenant isolation | NOT RUN | Service/repository inspection completed; integration tests absent |
| Webhook delivery | NOT RUN | Crypto/SSRF unit tests present; HTTP delivery not runtime-tested |
| SSRF protections | NOT RUN | Loopback/private-address tests present; test runner unavailable |
| Prometheus scraping | NOT RUN | Configuration and endpoint wiring inspected; services unavailable |
| Grafana dashboard | PASS | Dashboard JSON parsed successfully; 12 panels present |
| Load benchmarks | NOT RUN | Results remain explicitly unpopulated in `BENCHMARK_RESULTS.md` |
| Security audit | PASS WITH LIMITATIONS | Findings documented in `PRODUCTION_AUDIT.md` and `SECURITY_AUDIT.md` |

Release recommendation: **DO NOT RELEASE as a public multi-tenant production service until blocked tests run, aggregate metrics authorization is added, deployment secrets are supplied, and webhook egress is network-isolated.**
