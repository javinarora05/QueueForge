# Milestone 10 — critical reliability remediation

## Scope

This milestone addressed the highest-risk findings from the final release audit without adding new API product scope.

## Worker leases and fencing

Jobs now persist a UUID lease token and lease expiry. A claim assigns both values in the same conditional database update. A managed scheduler renews the lease approximately every third of the configured lease duration while a handler executes.

Completion, retry, and dead-letter transitions require PROCESSING state, matching worker ID, matching lease token, and lease expiry later than the transition timestamp.

Expired leases are the only jobs eligible for recovery. A worker that observes renewal failure stops attempting finalization. Redis remains at-least-once, so a message may be delivered again; the database token prevents an old worker from changing the recovered job's durable state.

A lease cannot undo an external side effect that happened before the worker lost ownership. External handlers still need idempotency keys or downstream fencing. QueueForge's local handlers are side-effect-free demonstrations.

## Production secret hardening

The default configuration now separates local and production profiles:

- local is the default profile and retains documented local-only defaults;
- production has no production secret values in source;
- production startup rejects missing, short, or known placeholder database passwords;
- production startup rejects missing, short, or known placeholder webhook encryption keys.

The webhook encryption requirement is at least 32 UTF-8 bytes. Placeholder values remain in .env.example and Compose only as local-development conveniences; production deployments must override them and select the production profile.

## Webhook dispatch pressure

Webhook dispatch now tracks delivery IDs admitted to the local executor, skips duplicates already admitted, and stops admitting work when the bounded executor is saturated. Rejected task submission removes the admission marker and leaves the database delivery row durable for a later poll. The existing conditional database claim remains the cross-instance ownership guard.

## Replay audit

Migration V7 adds webhook_replay_audits. A replay records tenant, original delivery, new delivery, authenticated API-key actor, timestamp, and outcome. The original delivery and its attempt history are preserved. A pessimistic row lock prevents two concurrent replays from both passing the failed-state check for the same original delivery.

## SSRF hardening

URL validation now rejects additional reserved IPv4 ranges and IPv4-mapped IPv6 private addresses. Delivery revalidates the target immediately before opening the HTTP connection, and redirects remain disabled. This is defense in depth, not a complete network boundary: production still requires egress allowlisting/firewalling and controlled DNS-rebinding tests. TLS hostname verification is retained by using the original HTTPS hostname.

## Tests added or updated

- Production secret validator unit tests.
- Worker lease renewal and lost-lease finalization tests.
- Reserved, metadata, and IPv4-mapped SSRF tests.
- Webhook executor admission and rejection-pressure tests.
- Retry tests updated for lease-token ownership.
- V7 migration for lease and replay-audit persistence.

## Verification status

Maven execution remains blocked in the current environment because dependency resolution cannot reach Maven Central. Docker/Testcontainers and PostgreSQL/Redis end-to-end checks therefore remain blocked. Compose configuration and static source/documentation checks can still be run and are reported in the final audit.

