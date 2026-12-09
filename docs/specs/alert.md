# alert service

Decides whether a zone is over its threshold and keeps the life cycle of each alert. Starts the alert saga.

## Data owned

DynamoDB table `crowdflow-<env>-alerts`: partition key `id`; GSI `byZone` (zoneId, createdAt) to find
the active alert of a zone without a scan. Capacity cache: in memory (Caffeine, 10 min), refreshed by
`venue.changed`.

## Endpoints

| Method | Path | Access | Result |
|---|---|---|---|
| POST | `/api/alerts/occupancy` | EMERGENCY_OPERATOR, VENUE_ADMIN, SUPER_ADMIN | body `{zoneId, venueId, currentCount}`; 201 with the alert when over threshold, 200 `{alert:null, occupancyPercent}` when not |
| GET | `/api/alerts?venueId=&status=` | any role | newest first |
| GET | `/api/alerts/{id}` | any role | 404 if missing |
| POST | `/api/alerts/{id}/acknowledge` | any role | 409 unless NOTIFIED or NOTIFY_FAILED |
| POST | `/api/alerts/{id}/retry-notification` | VENUE_ADMIN, SUPER_ADMIN | NOTIFY_FAILED → PENDING, publishes `alert.created` again; 409 otherwise |

## Rules

- `occupancyPercent = currentCount * 100 / capacity`.
- Threshold rules are strategies (`ThresholdRule`): `WARNING` at the zone's `alertThresholdPercent`
  (default 80), `CRITICAL` at 100. The highest matching rule wins.
- One active alert per zone: a new reading with the same or lower severity does not open another one.
  A higher severity opens a new alert.
- Status: `PENDING → NOTIFIED → ACKNOWLEDGED`, or `PENDING → NOTIFY_FAILED → (retry) PENDING`.

## Outbound calls

`GET venue /api/venues/{venueId}/zones/{zoneId}` with the caller's token relayed. Resilience4j:
2 s timeout, 3 attempts with exponential backoff, circuit breaker (50 % failures over 10 calls, 30 s
open). Fallback: the cached capacity. With no cached value the request fails with 503 and no alert is created.

## Events

Publishes `alert.created`. Consumes `notification.sent` and `notification.failed` (saga) and
`venue.changed` (evicts the zone from the capacity cache).

## Patterns

Strategy (`ThresholdRule`), Factory (`AlertFactory`), Repository (`AlertRepository` port with a
DynamoDB adapter), Ports and Adapters (hexagonal packages), Circuit Breaker (Resilience4j).

## Acceptance criteria and observable outcome

| # | Criterion | Test | Log / metric |
|---|---|---|---|
| L1 | 85 people in a zone of 100 (threshold 80) creates a WARNING alert in PENDING and publishes `alert.created` | `AlertServiceTest`, `AlertFlowIT` (LocalStack DynamoDB + Kafka) | log `alert.created id=… severity=WARNING` |
| L2 | 50 of 100 creates nothing | `AlertServiceTest` | — |
| L3 | With venue down the circuit opens and the cached capacity is used | `VenueClientResilienceTest` (WireMock) | `resilience4j_circuitbreaker_state{name="venue"} 1` |
| L4 | `notification.sent` moves the alert to NOTIFIED; `notification.failed` to NOTIFY_FAILED | `SagaListenerIT` | log `alert.saga id=… status=NOTIFIED` |
| L5 | Retry of a NOTIFY_FAILED alert publishes `alert.created` again | `AlertControllerTest` | `crowdflow_alerts_total{status}` counter |
