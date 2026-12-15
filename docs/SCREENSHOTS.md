# QueueForge screenshot guide

No runtime screenshots are committed because the environment used for this handoff could not start Docker or install frontend dependencies. This avoids presenting mock UI as a real product capture.

## Capture workflow

1. Copy .env.example to .env and set safe local values.
2. Run docker compose up --build.
3. Bootstrap a tenant and API key using docs/API_EXAMPLES.md.
4. Run the frontend at http://localhost:5173.
5. Capture the actual API-key console, webhook panel, monitoring panel, and running backend views.
6. Save images under docs/screenshots/ with descriptive names.
7. Redact API keys, webhook secrets, email addresses, tokens, and internal hostnames before sharing.

## Recommended captures

- overview-live-metrics.png: monitoring panel with live values.
- api-keys-one-time-secret.png: one-time creation state with the secret redacted.
- webhooks-delivery-history.png: endpoint and delivery history.
- swagger-job-submit.png: actual documented job request/response.
- grafana-queueforge-overview.png: optional Grafana dashboard with real scraped data.

The current frontend source exposes API-key management, webhook management, and monitoring panels. It does not currently claim dedicated job queue, DLQ, or multi-route pages; screenshots should not imply those pages exist.

