# Service specifications

Spec-driven development: each service has a spec written before its code. Every spec lists the
endpoints, the events, the data the service owns and the acceptance criteria. For each criterion it
also gives the **observable outcome**: the test, log line and metric that prove it works.

| Service | Spec | Database (owner) | Port |
|---|---|---|---|
| auth | [auth.md](auth.md) | RDS PostgreSQL `auth` | 8081 |
| venue | [venue.md](venue.md) | RDS PostgreSQL `venue` | 8082 |
| alert | [alert.md](alert.md) | DynamoDB `crowdflow-<env>-alerts` | 8083 |
| notification | [notification.md](notification.md) | RDS PostgreSQL `notification` | 8084 |

## Rules shared by every service

- **Database per service.** Each service is the only one that reads or writes its database. Any other
  service gets that data through the owner's REST API or its events, never through a shared schema.
- **Identity.** Keycloak (realm `crowdflow`) issues the access tokens. Every service is an OAuth2
  resource server that validates them against the realm JWKS. Roles: `SUPER_ADMIN`, `VENUE_ADMIN`, `EMERGENCY_OPERATOR`.
- **Events.** Kafka topics, JSON payloads, at-least-once delivery. Every consumer is idempotent and keyed
  by the event id. Publishers that change state in the same transaction use a transactional outbox.
- **Operations.** `/actuator/health` (liveness and readiness) and `/actuator/prometheus`. Logs are JSON
  lines with `traceId`. OpenAPI is served at `/v3/api-docs` and `/swagger-ui.html`.
- **CORS.** Only the QA and PROD web origins and `http://localhost:5173` are allowed.
- **SLA.** p95 below 3 s for every call between services. Every outbound call has a timeout.

## Event catalogue

| Topic | Producer | Consumers | Key | Payload |
|---|---|---|---|---|
| `venue.changed` | venue (outbox) | n8n WF2 venue-audit, alert (capacity cache) | venueId | `{eventId, type, venueId, zoneId?, occurredAt, data}` |
| `alert.created` | alert | notification | alertId | `{eventId, alertId, venueId, zoneId, severity, occupancyPercent, message, occurredAt}` |
| `notification.sent` | notification | alert (saga) | alertId | `{eventId, alertId, notificationId, channel, sentAt}` |
| `notification.failed` | notification | alert (saga) | alertId | `{eventId, alertId, notificationId, reason, failedAt}` |

## Alert saga (choreography)

```mermaid
sequenceDiagram
    participant A as alert
    participant K as Kafka
    participant N as notification
    participant W as n8n WF1
    A->>A: save Alert (PENDING)
    A->>K: alert.created
    K->>N: alert.created
    N->>N: save Notification (SENDING)
    N->>W: POST /webhook/alert-dispatch (circuit breaker, 3 s timeout)
    alt email sent
        N->>K: notification.sent
        K->>A: alert -> NOTIFIED
    else n8n down or circuit open
        N->>K: notification.failed
        K->>A: alert -> NOTIFY_FAILED (compensation)
        Note over A: POST /api/alerts/{id}/retry-notification puts it back to PENDING and publishes again
    end
```
