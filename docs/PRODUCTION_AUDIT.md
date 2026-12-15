# QueueForge Production Audit

Audit date: 2026-12-14

This review is based on repository inspection, static checks, Compose configuration validation, and attempted local verification. Maven, npm, Docker runtime, and Testcontainers execution were blocked by the local environment, so runtime claims are marked accordingly.

## Findings summary

| Area | Current implementation | Finding / evidence | Severity | Fix status |
|---|---|---|---|---|
| Job claiming | Conditional PostgreSQL update requires `QUEUED` and worker ownership | Prevents two workers claiming the same durable job; runtime test not executed | Low | Implemented; not runtime-retested |
| Worker recovery | Redis pending messages and stale `PROCESSING` rows are recovered on a schedule | At-least-once recovery path exists; lease timing has not been runtime-tested | Medium | Existing; test blocked |
| Outbox concurrency | Pending rows are now selected with `PESSIMISTIC_WRITE` inside the dispatcher transaction | Prevents concurrent dispatchers selecting the same pending rows; Redis failure still causes safe retry | High | Fixed; not runtime-retested |
| Outbox publication | Redis publish precedes database `PUBLISHED` update | Crash between those operations can duplicate a Redis message; job claim makes duplicate processing harmless | Medium | Accepted at-least-once behavior |
| Retry scheduler | Conditional `RETRY_SCHEDULED -> QUEUED` update | Concurrent schedulers create one retry event per successful transition | Low | Implemented; not runtime-retested |
| Webhook claiming | Conditional worker ownership and attempt count | Prevents concurrent delivery finalization; stale recovery now sends exhausted rows to `FAILED` | High | Fixed; not runtime-retested |
| Webhook replay | Creates a new delivery with a new event ID | Concurrent replay requests can create multiple intentional replays; no replay idempotency key exists | Medium | Unresolved |
| Idempotency | Tenant/key unique constraint and canonical request hash | Database constraint protects concurrent duplicate submissions | Low | Implemented; tests exist but blocked |
| Tenant isolation | Service/repository queries use authenticated tenant | Queue/metrics endpoints expose aggregate operational data to any tenant API key | High | Unresolved; role model required |
| API security | Hashed API keys, security filter, rate limiting, CORS configuration | Bootstrap and webhook encryption have local fallback secrets | High | Documented; deployment must override placeholders |
| SSRF | Scheme checks, DNS resolution, private/local IP blocking, redirects disabled | DNS can change between validation and socket connection without network sandboxing | High | Partially mitigated; egress proxy recommended |
| Database | Flyway V1–V6, foreign keys, indexes, tenant constraints | Migration chain is ordered and historical migrations were not modified; clean/existing DB runtime validation blocked | Medium | Static-reviewed; runtime not verified |
| API contracts | DTOs and centralized `ProblemDetail` handler | OpenAPI annotations/examples remain limited; not every endpoint has generated detailed schemas | Medium | Unresolved |
| Frontend | React API client, real metrics polling, key/webhook/monitoring panels | Build and browser checks blocked because npm dependencies are unavailable | Medium | Implemented; build not verified |
| Monitoring | Micrometer, Prometheus endpoint, Grafana profile, readiness groups | Compose and dashboard JSON validate; actual scrape/startup not verified | Medium | Implemented; runtime not verified |
| Docker | Non-root backend, health checks, internal DB/Redis ports, monitoring profile | Docker daemon unavailable; image build was not executed | Medium | Static-reviewed; runtime not verified |

## Distributed-systems assessment

Relay intentionally provides at-least-once delivery. Redis publication can be duplicated if a process fails after `XADD` and before the PostgreSQL update. Job claiming, delivery IDs, conditional ownership updates, and consumer recovery reduce the effect of duplicates but do not provide exactly-once business execution. Handlers and webhook consumers must be idempotent.

The outbox lock fix prevents multiple active dispatchers from selecting the same rows concurrently. It does not eliminate the crash window between Redis publication and database acknowledgement, which is the correct tradeoff for durable recovery without a distributed two-phase commit.

## Security assessment

No Critical issue was identified from static review. High-priority unresolved issues are aggregate operational-data authorization, deployment fallback secrets, and DNS-rebinding defense beyond application-level validation. These prevent a claim of production readiness for an untrusted multi-tenant public deployment.

## Performance assessment

Connection-pool settings, indexes, bounded worker executors, bounded polling batches, and low-cardinality metrics are present. No throughput, latency, memory, or recovery measurements were available because the local Maven/npm/Docker toolchain was blocked. See [BENCHMARK_RESULTS.md](BENCHMARK_RESULTS.md).

## Recommended next actions

1. Add an operator/admin role for aggregate queue, worker, and metrics visibility.
2. Add replay idempotency using a client-supplied replay key or a unique replay relation.
3. Deploy webhook egress through a network policy or proxy that enforces destination IP safety at connection time.
4. Run the complete Testcontainers suite and k6 scenarios in a working CI or local environment.
5. Add generated OpenAPI schemas and contract tests for every endpoint.
