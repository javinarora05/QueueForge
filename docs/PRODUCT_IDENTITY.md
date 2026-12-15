# QueueForge product identity

## One-line description

QueueForge is a reliable background processing and webhook delivery engine for teams that need durable asynchronous work without coupling job execution to request latency.

## Value proposition

QueueForge turns an accepted API request into observable, recoverable work. PostgreSQL protects durable state, Redis Streams distributes work, workers execute concurrently, and retry/DLQ controls make failures diagnosable instead of invisible.

## Technical description

QueueForge combines a Spring Boot API, PostgreSQL transactional outbox, Redis Streams consumer groups, database-backed worker ownership, persistent retry scheduling, tenant-scoped API-key security, and an asynchronous webhook delivery subsystem. It deliberately models at-least-once delivery and makes duplicate handling, recovery, and operational state explicit.

## Problems solved

- Work lost between a database commit and queue publication.
- Slow or unreliable downstream operations inside HTTP request threads.
- Duplicate requests and duplicate queue deliveries.
- Retry storms and permanently failing work.
- Missing execution history and weak incident visibility.
- Cross-tenant access to jobs or credentials.
- Unsafe webhook destinations and unverifiable webhook messages.

