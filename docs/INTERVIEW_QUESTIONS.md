# QueueForge interview questions and answers

Questions marked Limitation identify behavior that should be discussed honestly rather than overstated.

## Java and Spring Boot

1. Why constructor injection? It makes dependencies explicit and keeps services testable without field mutation.
2. What owns job submission? The submission service writes the job, idempotency record, and outbox event in one transaction.
3. Why is Hibernate ddl-auto validate? Flyway owns schema evolution; Hibernate validates rather than mutating schema.
4. How are controllers kept thin? Controllers validate DTOs and delegate tenant-scoped operations to services.
5. How are errors represented? ApiExceptionHandler centralizes validation and application errors.
6. Why disable open-in-view? It prevents accidental lazy database access during response serialization.
7. How is connection pooling configured? Hikari settings are environment-configurable in application.yml.
8. What are the local handlers? SEND_EMAIL, GENERATE_REPORT, and PROCESS_PAYMENT are safe side-effect-free demonstration handlers.

## Redis and distributed systems

9. Why Redis Streams? Streams provide entries, consumer groups, pending entries, and acknowledgements.
10. How are messages distributed? The queueforge-workers group assigns entries to unique worker consumers.
11. When is a message acknowledged? After the database records a durable processing outcome.
12. What if a worker dies before acknowledgement? The pending entry can be reclaimed, and stale processing state is recoverable.
13. Is delivery exactly once? No. QueueForge is at-least-once and protects state transitions against duplicate delivery.
14. What if the dispatcher dies after publishing? The outbox can be published again; the consumer database claim prevents a second active execution.
15. What is backpressure? Worker concurrency and bounded executors limit active work; queue and pending metrics reveal pressure.
16. What is the Redis failure policy? Durable job submission is protected by the outbox; rate limiting has an explicit fail-open/fail-closed setting. Limitation: full runtime failure injection remains environment-dependent.

## Database design

17. Why PostgreSQL for ownership? Conditional updates and relational constraints make claims, tenant filters, and idempotency uniqueness auditable.
18. How is duplicate submission prevented? A tenant-plus-idempotency-key unique constraint and canonical request hash handle retries and conflicts.
19. Why immutable attempts? Attempt rows preserve retry, ownership, duration, and error history.
20. Which indexes matter? Status, retry due time, tenant ownership, outbox publication, and webhook scheduling indexes support polling.
21. Pessimistic or optimistic locking? The implementation uses conditional transitions and locking where dispatcher claims require it. Limitation: it is not one generalized locking abstraction.
22. How is pagination bounded? Controllers clamp page size to a maximum of 100.
23. How does migration safety work? New schema changes are appended as Flyway migrations; historical migrations are not rewritten.
24. What is the biggest database risk? High-volume polling and large JSON payloads need production workload measurement and retention policies.

## System design

25. How would you scale to 10 million jobs/day? Partition workload by stream or tenant class, scale stateless API instances, add workers horizontally, tune PostgreSQL capacity, and monitor queue lag.
26. How would you scale from 3 to 100 workers? Increase consumer instances/concurrency carefully, use stable consumer names, monitor pending entries, and protect PostgreSQL with pool and claim limits.
27. Why not poll Redis from HTTP requests? It would couple request latency to asynchronous execution; the outbox/worker split isolates concerns.
28. Why use a DLQ? It stops indefinite retries and preserves context for deliberate replay.
29. How does jitter help? It spreads retry traffic so a dependency does not receive synchronized retry bursts.
30. How would priority queues work? Use priority-specific streams or a priority-aware dispatcher. Limitation: priority is persisted, but the current public path is not a full priority scheduler.
31. How would multiple regions work? Use regional queues and a durable global routing model; the current Compose deployment is single-region local.
32. How would stronger webhook ordering work? Partition by endpoint or aggregate key and serialize claims; the current model prioritizes concurrency and recovery.

## Security

33. How are API keys stored? Only cryptographic hashes are persisted; the raw key is returned once.
34. How is tenant identity selected? The API-key filter authenticates a tenant principal; services use TenantContext, not request input.
35. How is IDOR avoided? Repository and service queries include the authenticated tenant.
36. How are webhooks authenticated? QueueForge signs a timestamped payload with HMAC-SHA256 and protects secret material.
37. How is SSRF addressed? Schemes, DNS results, local/private ranges, and redirects are restricted and destinations are revalidated.
38. What remains for public deployment? Limitation: network-level egress isolation and stronger secret management should supplement application checks.
39. How does rate limiting work? An atomic Redis operation applies configurable limits and emits limit, remaining, reset, and retry headers.
40. What is deliberately public? Health and local Swagger are configurable; Prometheus is private by default.

## Observability and operations

41. Why counters versus timers? Counters measure volume and failures; timers measure execution and delivery latency with percentile support.
42. Which metric labels are forbidden? Job IDs, tenant IDs, URLs, API keys, and other unbounded values are not labels.
43. How do you find queue pressure? Combine queue depth, pending messages, active workers, processing count, and execution latency.
44. What does readiness mean? Actuator readiness includes database, Redis, and worker health groups; liveness checks process health.
45. How are logs correlated? The correlation filter places correlation and trace identifiers in the structured console pattern.
46. What would you alert on? Outbox backlog, queue depth growth, pending-message age, DLQ growth, webhook failure rate, and readiness failures.
47. What is not verified yet? Limitation: benchmark and full runtime integration evidence is marked NOT RUN or BLOCKED in the release checklist.
48. What is the key operational tradeoff? Durable relational state improves recovery and auditability, but requires database capacity planning as throughput grows.

