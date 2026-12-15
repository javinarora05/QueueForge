# QueueForge resume descriptions

## Short version

Built QueueForge, a Spring Boot and Redis Streams platform for durable asynchronous jobs and tenant-scoped webhook delivery.
Implemented transactional outbox publication, concurrent workers, persistent retries/DLQ, idempotent submissions, API-key security, and Micrometer/Prometheus observability.

## Detailed version

- Built a Java 21/Spring Boot asynchronous job platform backed by PostgreSQL and Redis Streams, separating HTTP acceptance from concurrent worker execution.
- Implemented a transactional outbox and consumer-group workers with conditional PostgreSQL claims, ownership checks, pending-message recovery, and durable attempt history.
- Added persistent exponential backoff with jitter, retry exhaustion into a tenant-scoped DLQ, manual replay, and cancellation of eligible jobs.
- Implemented tenant-scoped API-key authentication, hashed credentials, PostgreSQL idempotency keys, atomic Redis rate limiting, and security-focused error handling.
- Built an asynchronous webhook subsystem with protected secret material, HMAC-SHA256 signatures, SSRF validation, delivery attempts, retries, and replay; instrumented the system with Micrometer, Actuator, Prometheus, and Grafana.

## Technical version

QueueForge models at-least-once distributed processing explicitly. A PostgreSQL transaction persists a job, idempotency record, and outbox event. A dispatcher publishes the outbox event to queueforge:jobs; a queueforge-workers consumer group distributes messages to bounded workers. Workers claim jobs using conditional database transitions, record immutable attempts, and acknowledge Redis only after durable outcome state is written. Retry scheduling is persisted in PostgreSQL so backoff survives restarts; exhausted jobs enter a tenant-scoped DLQ. The same tenant boundary protects API keys, jobs, attempts, and webhook resources. Webhook delivery is asynchronous, signed with HMAC-SHA256, validated against SSRF targets, and tracked with persistent attempt history. Metrics and health signals are exposed through Micrometer and Actuator, with optional Prometheus/Grafana visualization.

No throughput claims are included because the repository benchmark status is NOT RUN.

