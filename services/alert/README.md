# alert service

Crowd alerts. A head count of a zone opens an alert when it reaches the alert threshold of the zone
(WARNING) or its capacity (CRITICAL); operators acknowledge and resolve it. Each new alert starts the
notification saga on Kafka.

## Endpoints

| Method | Path | Access |
|---|---|---|
| POST | `/api/alerts/occupancy` `{ venueId, zoneId, occupancy }` | any role. 201 with the alert, 204 under the threshold |
| GET | `/api/alerts?venueId=&activeOnly=true` | any role |
| GET | `/api/alerts/{id}` | any role |
| POST | `/api/alerts/{id}/acknowledge` | any role (409 if it is not OPEN) |
| POST | `/api/alerts/{id}/resolve` | any role (409 if already resolved) |

Swagger UI: `http://localhost:8084/swagger-ui.html`. Tokens come from the auth service.

## Rules

- Severity (`ThresholdSeverityPolicy`, Strategy pattern): `occupancy >= capacity` → CRITICAL,
  `occupancy >= alertOccupancy` → WARNING, otherwise no alert.
- One active alert per zone: a new head count over the threshold updates it; severity never goes down.
- Capacities are read from venue (`GET /api/venues/{id}/zones/{zoneId}`) with the caller's token.

## Resilience (ADR-14)

The call to venue has a 1 s connect and 2 s read timeout, 3 attempts 200 ms apart, and a circuit breaker
(window 10, opens at 50% failures, 15 s open). While it is open, or when venue is down, the last capacities
read for that zone are used; with none cached the API answers 503. A 404 from venue is not retried.
State: `GET /actuator/circuitbreakers`.

## Saga (ADR-15)

```
alert ──alert.created──▶ notification ──notification.sent───▶ alert: notificationStatus = SENT
                                      └─notification.failed─▶ alert: notificationStatus = FAILED (compensation)
```

`alert.created` (key = `venueId`):

```json
{ "eventId": "uuid", "alertId": "uuid", "venueId": "uuid", "zoneId": "uuid", "zoneName": "North stand",
  "severity": "WARNING | CRITICAL", "occupancy": 500, "capacity": 600, "message": "…", "occurredAt": "ISO-8601" }
```

The alert is saved before the event is published; a failed publish is logged and the alert stays PENDING.

## Storage: DynamoDB

Table `crowdflow-alerts` (`ALERTS_TABLE`): hash key `id`, global index `byVenue` (`venueId`).
On demand billing in AWS; DynamoDB Local in docker compose and in the tests.

## Architecture (hexagonal)

```
domain/        Alert (Factory: Alert.open), Severity, AlertStatus, SeverityPolicy (Strategy), ZoneCapacity
application/   AlertService and ports: AlertStore (Repository), ZoneCatalog, AlertEvents
adapter/in     REST controller, Kafka listener of notification.sent / notification.failed
adapter/out    DynamoDB store, venue client (Resilience4j), Kafka publisher
config/        DynamoDB client, venue client, topics, OpenAPI
```

## Configuration

| Variable | Default |
|---|---|
| `VENUE_URL` | `http://localhost:8082` (internal ALB in AWS) |
| `ALERTS_TABLE`, `AWS_REGION` | `crowdflow-alerts`, `us-east-1` (task role, no keys) |
| `DYNAMODB_ENDPOINT`, `DYNAMODB_CREATE_TABLES` | empty, `false` (DynamoDB Local: `http://dynamodb:8000`, `true`) |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` |
| `AUTH_JWKS_URI` | `http://localhost:8081/.well-known/jwks.json` |

## Tests

| Kind | Class | What |
|---|---|---|
| unit | `AlertTest`, `ThresholdSeverityPolicyTest`, `AlertServiceTest` | rules, severity, one alert per zone |
| unit | `VenueZoneCatalogTest` | retry, open breaker, cached fallback, 404 not retried (fake venue) |
| web | `AlertWebTest` | roles, validation, error codes |
| functional | `AlertApiIT` | Kafka + DynamoDB Local + fake venue: head count → `alert.created` → `notification.failed` → FAILED |

`mvn -pl alert -am verify` (Docker needed for Testcontainers). Coverage gate: 70% (JaCoCo).
