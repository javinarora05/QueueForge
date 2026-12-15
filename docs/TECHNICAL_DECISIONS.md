# QueueForge technical decisions

## PostgreSQL as source of truth

Problem: Redis delivery is not enough to prove accepted work exists after a restart.

Choice: Persist jobs, attempts, outbox events, retry state, tenants, idempotency records, and webhook delivery state in PostgreSQL.

Alternative and tradeoff: Redis-only queues are simpler, but make durable acceptance and relational history harder. QueueForge accepts database coordination cost for auditable recovery.

## Transactional outbox

Problem: Saving a job and publishing to Redis separately creates a loss window.

Choice: Write the job and outbox event in one transaction; a dispatcher publishes pending rows later.

Alternative and tradeoff: Direct publication has lower latency but needs a recovery mechanism. QueueForge accepts eventual publication and possible duplicate publication in exchange for a durable handoff.

## Redis Streams and consumer groups

Problem: Multiple workers need shared distribution, pending-entry visibility, and acknowledgement.

Choice: Redis Streams with the queueforge-workers consumer group.

Alternative and tradeoff: Lists are simpler but lack consumer-group pending entries. Kafka would add operational weight beyond this local platform.

## At-least-once delivery

Problem: A worker can finish durable state changes and crash before acknowledging Redis, or a dispatcher can crash after publishing.

Choice: Acknowledge after durable state transition and make repeated delivery harmless through conditional job claims and terminal-state checks.

Limitation: Exactly-once side effects are not guaranteed. External handlers must be idempotent or deduplicate.

## Database-backed ownership and recovery

Problem: Two consumers can observe the same job, and a worker can die during execution.

Choice: Conditional PostgreSQL transitions record worker ownership, timestamps, and recovery state; Redis pending entries and stale processing jobs are inspected for recovery.

Tradeoff: The database adds coordination cost, but makes ownership auditable and protects terminal state.

## Exponential backoff and DLQ

Problem: Immediate retries amplify outages, while permanent failures can retry forever.

Choice: Persist next_retry_at using configurable exponential backoff, cap, and jitter. Exhausted jobs become DEAD and require explicit replay.

Alternative and tradeoff: Fixed delays are predictable but synchronize retry waves. A DLQ preserves context at the cost of manual operations.

## Idempotency keys

Problem: Clients retrying HTTP can create duplicate jobs.

Choice: Hash the canonical validated request and enforce tenant-plus-key uniqueness in PostgreSQL.

Tradeoff: Idempotency records consume storage and require retention cleanup, but Redis-only deduplication would not be authoritative.

## Tenant isolation and API keys

Problem: A shared API must not allow one customer to inspect another customer's jobs or credentials.

Choice: Hash API keys, derive tenant identity in the security filter, and require tenant-qualified service/repository access.

Limitation: Administrative roles and key scopes are intentionally small in this portfolio implementation.

## HMAC webhooks and SSRF validation

Problem: Receivers need authenticity, while user-controlled target URLs can attack internal networks.

Choice: Sign timestamped payloads with HMAC-SHA256; protect secret material at rest; validate schemes, DNS resolution, private/local addresses, and redirects.

Limitation: Network-level egress isolation remains recommended for a public deployment because application-level DNS validation cannot eliminate every infrastructure-level rebinding risk.

## Prometheus and Grafana

Problem: Queue systems fail operationally without queue depth, worker, retry, and latency visibility.

Choice: Micrometer metrics feed optional Prometheus scraping and a provisioned Grafana dashboard.

Tradeoff: The dashboard is local-operations tooling, not a hosted alerting platform. Runtime numbers must come from the running system.

