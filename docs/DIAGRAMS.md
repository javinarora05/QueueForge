# QueueForge architecture diagrams

These diagrams describe only components present in the repository.

## High-level architecture

~~~mermaid
flowchart LR
  Browser[React frontend] --> API[Spring Boot REST API]
  API --> PG[(PostgreSQL)]
  API --> Redis[(Redis)]
  PG --> Outbox[Outbox dispatcher]
  Outbox --> Stream[queueforge:jobs]
  Stream --> Group[queueforge-workers]
  Group --> Workers[Concurrent job workers]
  Workers --> PG
  PG --> Retry[Retry scheduler]
  PG --> WebhookWorker[Webhook delivery worker]
  WebhookWorker --> Receiver[Validated HTTP endpoint]
  API --> Micrometer[Micrometer and Actuator]
  Micrometer --> Prom[Prometheus optional profile]
  Prom --> Grafana[Grafana optional profile]
~~~

## Job processing lifecycle

~~~mermaid
sequenceDiagram
  participant C as Client
  participant A as API
  participant P as PostgreSQL
  participant O as Outbox dispatcher
  participant R as Redis Stream
  participant W as Worker
  C->>A: POST /api/v1/jobs
  A->>P: job + idempotency + outbox transaction
  A-->>C: 202 Accepted
  O->>P: read pending outbox
  O->>R: publish job event
  W->>R: consume as group member
  W->>P: conditional QUEUED to PROCESSING claim
  W->>P: COMPLETED, retry, FAILED, or DEAD
  W->>R: acknowledge after durable outcome
~~~

## Webhook delivery lifecycle

~~~mermaid
sequenceDiagram
  participant J as Job state transition
  participant P as PostgreSQL
  participant W as Webhook worker
  participant E as Endpoint
  J->>P: persist event and delivery row
  W->>P: claim delivery attempt
  W->>W: timestamp and HMAC-SHA256
  W->>E: HTTP POST, redirects disabled
  E-->>W: 2xx, error, or timeout
  W->>P: attempt result and next attempt
  W->>P: terminal success or failure
~~~

## Docker Compose deployment

~~~mermaid
flowchart TB
  Network[Compose internal network]
  PG[postgres:17-alpine] --- Network
  R[redis:7-alpine] --- Network
  B[backend container] --- Network
  F[frontend container] --- Network
  P[prometheus monitoring profile] --- Network
  G[grafana monitoring profile] --- Network
  B --> PG
  B --> R
  F --> B
  P --> B
  G --> P
  PG --- V1[(Postgres volume)]
  R --- V2[(Redis volume)]
  P --- V3[(Prometheus volume)]
  G --- V4[(Grafana volume)]
~~~

