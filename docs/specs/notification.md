# notification service

Delivers alert notifications by email through n8n and reports the result back to the saga.

## Data owned

RDS PostgreSQL `notification`: table `notifications` (id, alert_id unique, venue_id, channel = EMAIL,
recipient, subject, body, status SENDING | SENT | FAILED, attempts, last_error, created_at, updated_at).

## Endpoints

| Method | Path | Access | Result |
|---|---|---|---|
| GET | `/api/notifications?alertId=&status=` | any role | newest first |
| GET | `/api/notifications/{id}` | any role | 404 if missing |

## Flow

1. Consume `alert.created`. If a notification for that `alertId` is already SENT, skip it
   (idempotent). Otherwise save it as SENDING.
2. `POST {n8n}/webhook/alert-dispatch` with `{notificationId, alertId, subject, body, recipient}`.
   n8n WF1 sends the email and answers 200.
3. 2xx: mark SENT and publish `notification.sent`. Error, timeout or open circuit: mark FAILED and
   publish `notification.failed` with the reason.

## Resilience

Resilience4j around the n8n call: 3 s timeout, 2 retries (only on 5xx and timeouts), circuit breaker
(50 % failures over 10 calls, 30 s open). The Kafka listener commits only after the result event is published.

## Patterns

Ports and Adapters (`Messenger` port, `N8nEmailMessenger` adapter), Repository, Saga participant
(choreography), Circuit Breaker, idempotent consumer.

## Acceptance criteria and observable outcome

| # | Criterion | Test | Log / metric |
|---|---|---|---|
| N1 | An `alert.created` with n8n up ends SENT and publishes `notification.sent` | `NotificationServiceTest`, `NotificationFlowIT` (Postgres + Kafka + WireMock) | log `notification.sent alertId=…` |
| N2 | With n8n down it ends FAILED and publishes `notification.failed` | `NotificationFlowIT` | `crowdflow_notifications_total{status="FAILED"}` |
| N3 | After 5 failures the circuit opens and calls fail fast (< 50 ms) | `N8nResilienceTest` | `resilience4j_circuitbreaker_state{name="n8n"}` |
| N4 | The same `alert.created` delivered twice sends only one email | `NotificationServiceTest` | — |
