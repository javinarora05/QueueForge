# QueueForge (Relay) Resume Bullets & Project Summary

> **Note:** No fabricated throughput, latency, scale, reliability percentages, or user counts are included. Replace `[X]` placeholders only with measurements you directly observe in a running benchmark.

## Three concise technical resume bullets

- Engineered **QueueForge (Relay)**, a multi-tenant asynchronous job queue and webhook delivery platform in **Java 21 / Spring Boot 3.5**, using the **PostgreSQL transactional outbox** pattern and **Redis 7 Streams** (`queueforge-workers` consumer group) to decouple HTTP acceptance (`202 Accepted`) from background execution.
- Implemented **lease-based worker fencing** (UUID lease tokens, periodic renewal, conditional `QUEUED -> PROCESSING` claims), **persistent exponential backoff with jitter**, tenant-scoped **dead-letter queue (DLQ)** replay, **database-backed idempotency** (`Idempotency-Key` with SHA-256 request hashing), and **atomic Redis Lua rate limiting**.
- Built an **outbound webhook engine** featuring **AES-GCM** secret encryption at rest, **HMAC-SHA256** request signing, **SSRF protection** (private/loopback/metadata/IPv4-mapped IPv6 blocking with redirect disabled), pessimistic-locked **replay auditing**, **Micrometer/Prometheus** observability, and a **React 19 / Vite 7** operations console.

## Detailed project description

QueueForge (Relay) is a distributed background job processing and webhook delivery engine designed around durable state ownership and at-least-once delivery safety. Incoming job requests are persisted atomically alongside an outbox event and optional idempotency record in PostgreSQL (Flyway `V1`–`V7`), then published to Redis Streams by a polling outbox dispatcher. Concurrent workers claim jobs via conditional SQL updates with renewable lease tokens to fence out stale workers, record append-only attempt histories, and schedule retries persistently without blocking worker threads. Exhausted jobs transition to a tenant-scoped DLQ for explicit replay. Outbound webhooks encrypt tenant secrets with AES-GCM, sign payloads with HMAC-SHA256, enforce SSRF validation and bounded executor admission, and log replay audits.

## Technologies used

- **Backend:** Java 21, Spring Boot 3.5, Spring Web, Spring Security, Spring Data JPA, Spring Data Redis, Flyway, Micrometer, Springdoc OpenAPI
- **Data & Messaging:** PostgreSQL 17, Redis 7 (Streams, Consumer Groups, Lua scripting)
- **Frontend:** React 19, Vite 7, Axios, Lucide React
- **Observability & Infrastructure:** Docker Compose, Spring Boot Actuator, Prometheus, Grafana
- **Testing:** JUnit 5, Mockito, Spring Boot Test, Testcontainers

## Legitimately claimable measurable results (and placeholders for live benchmarks)

**Verified today (M12):**
- **7** Flyway schema migrations (`V1`–`V7`) covering jobs, outbox events, append-only attempt history, multi-tenant API keys, idempotency, webhooks, and replay audits.
- **22** backend unit tests passing (`mvn clean test -Dtest="!*IntegrationTest"`), **0** failures, **0** errors; backend JAR packaging (`mvn package -DskipTests`) and frontend production bundle (`vite build`, 1,641 modules in ~2.5s) verified.

**Placeholders (measure via `ops/k6` and Actuator/Prometheus before claiming):**
- Sustained job ingestion throughput of `[X] jobs/sec` at `[X] ms` p95 API acceptance latency under `[X]` concurrent virtual users.
- End-to-end job dispatch-to-completion p95 latency of `[X] ms` with `[X]` concurrent workers.
- Worker crash recovery within `[X] s` (configured `30s` lease / `10s` recovery interval).
