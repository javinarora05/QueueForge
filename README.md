# QueueForge

QueueForge is an asynchronous job queue and webhook delivery engine. The project is being built incrementally around a PostgreSQL transactional outbox and Redis Streams.

## Current milestone

The current implementation includes:

- Java 21 / Spring Boot 3.5
- PostgreSQL 17 with Flyway migrations
- Redis 7 with a Redis Stream outbox publisher
- Transactional job submission via `POST /api/v1/jobs`
- Job listing and lookup endpoints
- Redis Streams consumer group `queueforge-workers`
- Configurable concurrent workers, defaulting to 3
- Conditional PostgreSQL job claiming and worker ownership
- Safe local demo handlers for `SEND_EMAIL`, `GENERATE_REPORT`, and `PROCESS_PAYMENT`
- Pending message claiming and stale `PROCESSING` job recovery
- Worker and queue statistics APIs
- Persistent retry scheduling with exponential backoff and jitter
- Immutable job attempt history
- Dead Letter Queue state and inspection APIs
- Cancellation for queued and retry-scheduled jobs
- Validation, Problem Details errors, Actuator health/metrics, and Swagger UI

## Run the foundation

```powershell
Copy-Item .env.example .env
docker compose up --build
```

Submit a job:

```powershell
Invoke-RestMethod -Method Post http://localhost:8080/api/v1/jobs `
  -ContentType 'application/json' `
  -Body '{"type":"email.send","payload":{"to":"demo@example.com"}}'
```

The API returns `202 Accepted`. The job and its outbox event are committed in one PostgreSQL transaction; the dispatcher then publishes the event to the `queueforge:jobs` Redis Stream.

Workers consume the stream using the `queueforge-workers` consumer group. A worker first changes the job from `QUEUED` to `PROCESSING` using a conditional database update. Only the worker that owns that row can write `COMPLETED` or `FAILED`. Redis acknowledgement happens after that durable database transition.

Run the 20-job demonstration after the stack is healthy:

```powershell
.\scripts\demo-workers.ps1
docker compose exec redis redis-cli XLEN queueforge:jobs
docker compose exec redis redis-cli XPENDING queueforge:jobs queueforge-workers
```

Useful endpoints:

- `GET /api/v1/workers`
- `GET /api/v1/queue/stats`
- `GET /actuator/health`
- `GET /swagger-ui.html`

Configure worker behavior with `QUEUEFORGE_WORKER_CONCURRENCY`, `QUEUEFORGE_WORKER_CLAIM_IDLE_TIME`, and the recovery interval variables in `application.yml`.

Retry behavior is configured with `QUEUEFORGE_RETRY_INITIAL_DELAY`, `QUEUEFORGE_RETRY_BACKOFF_MULTIPLIER`, `QUEUEFORGE_RETRY_MAX_DELAY`, `QUEUEFORGE_RETRY_JITTER_ENABLED`, and `QUEUEFORGE_RETRY_JITTER_RATIO`. See [docs/MILESTONE_3.md](docs/MILESTONE_3.md) for the state machine and retry demonstration.

Swagger UI is available at http://localhost:8080/swagger-ui.html and health at http://localhost:8080/actuator/health.

## Development build

Maven must run with Java 21. The repository is intentionally separate from the other projects in the workspace:

```powershell
$env:JAVA_HOME='C:\Users\sukhd\scoop\apps\temurin21-jdk\current'
& "$env:JAVA_HOME\bin\java.exe" -version
mvn test
```

Authentication, webhooks, dashboard, and integration/load test expansion follow after this retry/DLQ milestone.
