# QueueForge Security Audit Notes

## Addressed

- API keys are generated with `SecureRandom`, hashed before persistence, and never logged.
- Tenant ownership is derived from Spring Security, not request input.
- Idempotency uses a PostgreSQL uniqueness constraint and canonical request hash.
- Rate limiting is atomic in Redis and fail-closed by default.
- Webhook secrets are AES-GCM encrypted and omitted from DTOs.
- Webhook URLs are restricted to HTTP(S), validated against resolved private/local addresses, and delivered without redirects.
- Actuator details are hidden; Prometheus exposure is explicitly configurable.
- PostgreSQL and Redis are internal Compose services by default.
- Runtime backend container uses a non-root user.

## Remaining risks

- API keys currently represent tenant credentials and do not provide administrator/operator roles. The authenticated metrics and queue endpoints therefore expose aggregate operational values to any tenant key; a role model should be added before multi-tenant production use.
- DNS validation and the subsequent HTTP connection are not an OS-level network sandbox. Use an egress proxy or isolated network for high-assurance SSRF defense.
- The default local encryption/bootstrap values must be replaced through environment or secret management before deployment.
- Full OpenTelemetry span export is not configured. Correlation IDs and W3C traceparent extraction are present; add an OTLP exporter and sampling policy when a tracing backend is selected.
- Dependency vulnerability scanning requires network/package tooling and was not run in this workspace.
