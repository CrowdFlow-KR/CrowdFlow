# notification service

Sends each crowd alert to the channels of its venue (email or Telegram) through n8n, and answers the
alert service with the result: the second step of the alert saga.

## Endpoints

| Method | Path | Access |
|---|---|---|
| GET | `/api/notifications/channels?venueId=` | any role |
| POST | `/api/notifications/channels` `{ venueId?, type: EMAIL \| TELEGRAM, target }` | SUPER_ADMIN, VENUE_ADMIN |
| DELETE | `/api/notifications/channels/{id}` | SUPER_ADMIN, VENUE_ADMIN |
| GET | `/api/notifications/deliveries?venueId=` | any role |

A channel without `venueId` receives the alerts of every venue. The same channel cannot be added twice (409).
Swagger UI: `http://localhost:8085/swagger-ui.html`.

## Saga step (ADR-15)

1. `alert.created` arrives (consumer group `notification`).
2. Already handled this `alertId`? Ignore it (idempotent consumer: deliveries are keyed by `alertId`).
3. No channel for the venue → `notification.failed` (`reason`).
4. POST to the n8n webhook `alert-dispatch` (WF1) with the alert and its recipients.
5. Accepted → `notification.sent` (`channels`); n8n down after the retries → `notification.failed`.

WF1 (`automation/n8n/workflows/alert-dispatch.json`) records each dispatch once in the `alert_dispatch`
table of the automation database, readable at `GET /webhook/alert-dispatch-log?venueId=`. Delivering the
email itself needs SMTP credentials, which are set in n8n and never stored in the repo.

The alert service applies the answer; `notification.failed` is its compensation (the alert records
that nobody was notified, so the operator calls by phone).

## Resilience (ADR-14)

The n8n call has a 1 s connect and 3 s read timeout, 3 attempts 500 ms apart, and a circuit breaker
(window 10, opens at 50% failures, 30 s open). An open breaker fails at once without retrying.
State: `GET /actuator/circuitbreakers`.

## Storage: PostgreSQL (own database)

`notification_channels` and `deliveries` (status RECEIVED / SENT / FAILED, attempts, error).
Schema by Flyway (`db/migration`). RDS PostgreSQL in AWS.

## Configuration

| Variable | Default |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local PostgreSQL, database `notification` |
| `N8N_URL`, `N8N_ALERT_WEBHOOK` | `http://localhost:5678`, `/webhook/alert-dispatch` |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` |
| `AUTH_JWKS_URI` | `http://localhost:8081/.well-known/jwks.json` |

## Tests

| Kind | Class | What |
|---|---|---|
| unit | `NotificationModelTest`, `NotificationServiceTest` | channels, idempotency, sent and failed answers |
| unit | `N8nMessengerTest` | retries and open breaker against a fake n8n |
| web | `NotificationWebTest` | roles and validation |
| functional | `NotificationApiIT` | PostgreSQL + Kafka + fake n8n: sent, failed, duplicate ignored |

`mvn -pl notification -am verify` (Docker needed for Testcontainers). Coverage gate: 70% (JaCoCo).
