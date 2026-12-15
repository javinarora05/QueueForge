# QueueForge interview revision guide

Use these prompts to explain the actual repository, not a generic queue product.

## Core architecture

1. Draw the path from POST /api/v1/jobs to PostgreSQL, outbox, Redis Stream, consumer group, worker claim, and final state.
2. Why is PostgreSQL the source of truth rather than Redis?
3. What failure window does the transactional outbox close?
4. What duplicate can still happen after outbox publication?
5. Why is QueueForge at-least-once rather than exactly-once?
6. What does the worker's conditional claim protect?
7. What does it not protect? Explain the unresolved long-running lease/fencing gap.

## Java and Spring Boot

8. Explain constructor injection and how the services are tested.
9. What does the @Transactional boundary cover in JobSubmissionWriter?
10. Why is Hibernate schema validation used with Flyway?
11. How do scheduled dispatchers interact with transactions?
12. How do managed executors and SmartLifecycle participate in shutdown?
13. Why should unexpected handler errors be classified carefully rather than retried forever?
14. What would you change in the current exception response policy before public exposure?

## PostgreSQL and transactions

15. Explain the tenant-plus-idempotency-key unique constraint.
16. How does a concurrent duplicate request resolve after a constraint race?
17. Why are attempt rows append-only?
18. Which indexes support due retries, outbox polling, tenant lists, and webhook delivery?
19. What happens if Redis publication succeeds but the outbox transaction commits late?
20. What happens if PostgreSQL commits a completion but Redis acknowledgement fails?
21. How would you add a lease version/fencing token without rewriting the state machine?

## Redis Streams

22. Explain queueforge:jobs and queueforge-workers.
23. What is a pending entry?
24. Why is acknowledgement delayed until durable outcome?
25. How does recovery claim stale pending entries?
26. How can repeated Redis entries be harmless?
27. What does the implementation do when Redis is down during outbox publication?
28. What runtime evidence is still missing? Redis/Testcontainers execution is blocked in this workspace.

## Retry and DLQ

29. Explain nextRetryAt and why workers do not sleep.
30. How does exponential backoff with jitter avoid retry synchronization?
31. How does the max-attempt comparison move a job to DEAD?
32. Does DLQ replay erase attempt history? No; it resets queue state while existing attempt rows remain.
33. Is there a dedicated replay audit table? No; this is a documented limitation.
34. What should be measured under a retry storm?

## Webhooks

35. Explain how a delivery row is claimed and how attempt_count changes.
36. What headers carry event, delivery, timestamp, and HMAC signature?
37. What exact bytes are signed? The timestamp, a dot, and the JSON body.
38. Which HTTP responses are retryable?
39. How does replay preserve the original delivery?
40. Why is application SSRF validation not a complete network security boundary?
41. How would you test DNS rebinding and redirect behavior in a controlled environment?

## Security and multi-tenancy

42. Where does tenant identity come from?
43. What is stored for an API key?
44. Why is SHA-256 acceptable for this random high-entropy API-key design, and when would a KDF be preferable?
45. How are cross-tenant job, attempt, webhook, and API-key queries constrained?
46. What does the Redis rate-limit Lua script make atomic?
47. Which endpoints are intentionally public?
48. What placeholder-secret behavior must change before production?

## Docker and observability

49. Explain service dependencies and health checks in Compose.
50. Why was the frontend Dockerfile changed to npm ci with package-lock.json?
51. Which metrics are counters, gauges, and timers?
52. Why are tenant IDs and job IDs excluded from labels?
53. How does Prometheus reach the private Actuator endpoint in the monitoring profile?
54. What is the difference between liveness and readiness here?
55. Which alert would reveal outbox starvation?
56. Which alert would reveal worker or webhook backlog growth?

## Evidence discipline

57. Which commands actually passed? Compose config and static documentation checks.
58. Which commands were blocked? Maven dependency resolution, Docker startup, database/Redis integration, and frontend build.
59. Why must benchmark tables remain NOT RUN?
60. What is the honest release recommendation? Ready with limitations for a local demo, not production-ready.

