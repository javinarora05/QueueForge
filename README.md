# QueueForge

> Reliable background processing and webhook delivery at scale.

QueueForge is a production-minded asynchronous job queue and webhook delivery engine. It accepts work through an authenticated REST API, durably records each request in PostgreSQL, publishes work through a transactional outbox to Redis Streams, and processes it with concurrent workers. Failed work is retried with persistent exponential backoff and eventually isolated in a tenant-scoped dead-letter queue.

## Live deployment (Render)

- **Frontend:** https://queueforge-frontend-mjts.onrender.com
- **Backend API:** https://queueforge-backend-fc7t.onrender.com
- **Health:** https://queueforge-backend-fc7t.onrender.com/actuator/health

The project demonstrates durable acceptance, at-least-once delivery, duplicate-message safety, worker recovery, idempotent APIs, tenant isolation, secure webhooks, rate limiting, and operational visibility.

## Product value

QueueForge gives developer teams a control plane for background work that should not run in an HTTP request. It provides a durable handoff from API request to worker, preserves execution history, and offers a safe path from transient failure to retry to manual recovery.

Target users are developers building SaaS integrations, report generation, payment workflows, notification pipelines, and other workloads that need reliable asynchronous execution without coupling request latency to downstream processing.

## Features

- PostgreSQL transactional outbox for durable job acceptance.
- Redis Streams consumer group for distributed work distribution.
- Configurable concurrent workers with conditional database job claiming.
- Safe local handlers for SEND_EMAIL, GENERATE_REPORT, and PROCESS_PAYMENT.
- Persistent retry scheduling with exponential backoff and jitter.
- Immutable job-attempt history and tenant-scoped DLQ replay.
- PostgreSQL-backed idempotency keys for job submission.
- Hashed API keys, tenant isolation, CORS controls, and Redis-backed rate limiting.
- Tenant-scoped webhooks with protected secret material, HMAC-SHA256 signing, retries, replay, and SSRF validation.
- Micrometer metrics, Actuator health probes, Prometheus scraping, Grafana provisioning, and correlation IDs.
- React/Vite security, webhook, and monitoring console.

## Technology

| Layer | Technology |
|---|---|
| API and workers | Java 21, Spring Boot 3.5, Spring Web, Spring Security, Spring Data JPA, Spring Data Redis |
| Persistence | PostgreSQL 17, Flyway |
| Queue | Redis 7 Streams and consumer groups |
| Frontend | React 19, Vite 7, Axios, Lucide React |
| Operations | Docker Compose, Actuator, Micrometer, Prometheus, Grafana |
| Testing | JUnit 5, Mockito, Spring Boot Test, Testcontainers-oriented integration tests |

## High-level architecture

~~~mermaid
flowchart LR
  UI[React console] --> API[Spring Boot API]
  API --> DB[(PostgreSQL)]
  API --> RL[Redis rate limiter]
  DB --> OB[Transactional outbox]
  OB --> OD[Outbox dispatcher]
  OD --> RS[(Redis Streams)]
  RS --> CG[queueforge-workers consumer group]
  CG --> W[Concurrent job workers]
  W --> DB
  DB --> RR[Persistent retry scheduler]
  DB --> DLQ[Dead-letter state]
  DB --> WD[Webhook delivery worker]
  WD --> HTTP[Validated HTTP endpoint]
  API --> M[Micrometer]
  M --> P[Prometheus]
  P --> G[Grafana]
~~~

PostgreSQL is the source of truth. Redis is the distribution and coordination layer, not the durable job database. A job and its outbox event are committed in one transaction; the dispatcher may publish more than once, so consumers use database ownership checks and at-least-once-safe state transitions.

## Job lifecycle

~~~mermaid
stateDiagram-v2
  [*] --> QUEUED: submit
  QUEUED --> PROCESSING: conditional worker claim
  PROCESSING --> COMPLETED: handler succeeds
  PROCESSING --> RETRY_SCHEDULED: retryable failure
  PROCESSING --> FAILED: non-retryable failure
  RETRY_SCHEDULED --> QUEUED: next_retry_at is due
  PROCESSING --> DEAD: attempts exhausted
  QUEUED --> CANCELLED: cancel request
  RETRY_SCHEDULED --> CANCELLED: cancel request
  DEAD --> QUEUED: explicit replay
~~~

## Webhook lifecycle

~~~mermaid
flowchart LR
  E[Job event] --> D[Persist delivery row]
  D --> R[Resolve subscribed endpoints]
  R --> A[Claim delivery attempt]
  A --> S[Timestamp and HMAC-SHA256]
  S --> H[HTTP POST with redirects disabled]
  H -->|2xx| C[COMPLETED]
  H -->|timeout or 5xx| B[Persistent backoff]
  B -->|attempts remain| A
  B -->|exhausted| F[FAILED]
~~~

## Data model and Redis

Flyway migrations V1-V6 create and evolve jobs, outbox events, attempts, tenants, API keys, idempotency records, webhook endpoints, deliveries, and observability indexes. Important ownership and uniqueness constraints are enforced in PostgreSQL. Job and delivery attempt history is append-only rather than overwritten.

The default stream is queueforge:jobs and the consumer group is queueforge-workers. The dispatcher publishes a job identifier and metadata. Each worker has a unique consumer identity and first claims the corresponding PostgreSQL row from QUEUED to PROCESSING. Redis acknowledgement occurs only after a durable outcome. Pending entries and stale processing jobs are recovered by worker recovery paths.

## Retry, DLQ, and idempotency

Retry scheduling is persisted in next_retry_at; workers never sleep to implement backoff. The default policy is five attempts, a two-second initial delay, multiplier 2.0, five-minute cap, and optional 20% jitter. Exhausted jobs become DEAD and remain available through /api/v1/dlq until an authorized tenant-scoped replay.

POST /api/v1/jobs accepts Idempotency-Key. The validated request is canonically hashed and stored with the tenant and resulting job. A database unique constraint handles concurrent duplicates. An identical replay returns the original job with Idempotent-Replay: true; a changed request returns a conflict.

Business endpoints require X-API-Key. Only a hash is stored, and a newly created raw key is returned once. The authenticated tenant comes from the security context, never from a request body. Webhook target URLs are validated and revalidated against resolved addresses; localhost/private destinations and redirects are rejected.

## Observability

Actuator exposes health, metrics, and optionally Prometheus endpoints. QueueForge registers counters, gauges, and percentile-capable timers for submissions, completions, retries, DLQ entries, worker activity, queue depth, outbox backlog, webhook delivery, rate-limit rejection, authentication failures, and HTTP requests. Metric labels avoid tenant IDs, job IDs, URLs, and API keys.

~~~powershell
docker compose --profile monitoring up --build
~~~

The provisioned dashboard is ops/grafana/dashboards/queueforge-overview.json. It uses Prometheus queries and is not a source of fabricated statistics.

## Local setup

Prerequisites: Java 21, Maven, Docker Compose v2, Node.js/npm, and k6 for load scripts.

~~~powershell
Copy-Item .env.example .env
docker compose up --build
~~~

The API is at http://localhost:8080, the frontend at http://localhost:5173, Swagger UI at http://localhost:8080/swagger-ui.html, and health at http://localhost:8080/actuator/health.

Create a local tenant and initial API key through the bootstrap endpoint. If QUEUEFORGE_BOOTSTRAP_TOKEN is configured, send it in X-Bootstrap-Token. See docs/API_EXAMPLES.md.

The environment used to prepare this repository did not have a working Docker daemon, Maven dependency resolution, or npm registry access, so runtime screenshots and benchmark numbers are intentionally not claimed.

## Documentation

- [API examples](docs/API_EXAMPLES.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Architecture diagrams](docs/DIAGRAMS.md)
- [Product identity](docs/PRODUCT_IDENTITY.md)
- [Technical decisions](docs/TECHNICAL_DECISIONS.md)
- [Demo runbook](docs/DEMO_RUNBOOK.md)
- [Five-minute demo script](docs/DEMO_SCRIPT.md)
- [Interview preparation](docs/INTERVIEW_PREPARATION.md)
- [Resume bullets](docs/RESUME_BULLETS.md)
- [Resume descriptions](docs/RESUME_DESCRIPTION.md)
- [Interview questions](docs/INTERVIEW_QUESTIONS.md)
- [Screenshot guide](docs/SCREENSHOTS.md)
- [Operations](docs/OPERATIONS.md)
- [Production audit](docs/PRODUCTION_AUDIT.md)
- [Final release audit](docs/FINAL_RELEASE_AUDIT.md)
- [Final demo checklist](docs/FINAL_DEMO_CHECKLIST.md)
- [Known limitations](docs/KNOWN_LIMITATIONS.md)
- [Interview revision guide](docs/INTERVIEW_REVISION_GUIDE.md)
- [Benchmark status](docs/BENCHMARK_RESULTS.md)

## Verification

~~~powershell
cd backend
mvn test

cd ../frontend
npm install
npm run build
~~~

The current verification record is in docs/RELEASE_CHECKLIST.md. It distinguishes passed static checks from runtime checks blocked by unavailable local services or dependencies.

## Known limitations

- No verified local throughput or latency benchmarks are claimed; see docs/BENCHMARK_RESULTS.md.
- The frontend currently presents API-key, webhook, and monitoring panels; a complete multi-page job/DLQ navigation experience is not claimed.
- Runtime Docker, PostgreSQL, Redis, Maven, and frontend build verification must be repeated on a machine with those services and registry access.
- Webhook delivery is at-least-once, not exactly-once. Downstream consumers should deduplicate by delivery or event identifiers.

## Future improvements

Validated next steps include richer job/DLQ dashboard pages, OpenTelemetry exporter integration, stronger deployment secret management, network-level webhook egress isolation, and measured load-test baselines.
