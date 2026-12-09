# Integration guide

## API versioning

All client-facing endpoints are planned under `/api/v1`. The current `api/openapi.yaml` is the contract for the health endpoint and administrator-only host metrics. It does not yet define mobile account or messaging operations.

## Rules for future integrations

- Treat OpenAPI as the source of truth for HTTP request/response shapes.
- Keep API compatibility explicit; introduce breaking changes in a new version.
- Android clients call the API over TLS and never access PostgreSQL directly.
- Use stable opaque identifiers for users, devices, conversations and messages.
- Define idempotency for message submission and explicit delivery/read states before implementing retries.
- Define a WebSocket event envelope, reconnect/resume cursor and heartbeat behavior before enabling real-time messaging.
- Do not log message bodies, passwords, access tokens or private keys.
- Design end-to-end encryption separately; do not claim server-side encryption or HTTPS is E2EE.

## Not implemented in v0.1

Mobile authentication, registration, contact discovery, conversation creation, message send/receive, WebSockets, attachment transfer, push notifications and end-to-end encryption.
