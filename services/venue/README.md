# venue service

Venues, zones (capacity and alert threshold) and exits. Every change is published on the Kafka topic `venue.changed` using the Transactional Outbox pattern.

## Endpoints

| Method | Path | Access |
|---|---|---|
| GET | `/api/venues`, `/api/venues/{id}` | any role |
| POST, DELETE | `/api/venues`, `/api/venues/{id}` | ADMIN |
| GET | `/api/venues/{id}/zones`, `/api/venues/{id}/zones/{zoneId}` | any role |
| POST | `/api/venues/{id}/zones` | ADMIN |
| GET | `/api/venues/{id}/exits` | any role |
| POST | `/api/venues/{id}/exits` | ADMIN |

Swagger UI: `http://localhost:8082/swagger-ui.html`. Tokens come from the auth service.

## Rules

- The sum of zone capacities cannot exceed the venue capacity (422).
- An exit must belong to a zone of the same venue.
- `alertOccupancy = ceil(capacity * alertThresholdPercent / 100)`.

## Events: `venue.changed`

Key = `venueId` (keeps the order per venue). Value:

```json
{ "eventId": "uuid", "type": "VENUE_CREATED | VENUE_DELETED | ZONE_ADDED | EXIT_ADDED",
  "venueId": "uuid", "occurredAt": "ISO-8601", "data": { } }
```

The change and its event are saved in the same transaction (`outbox_events` table). `OutboxRelay` sends pending events every 2 s. Delivery is at-least-once, so consumers must ignore an `eventId` they have already processed (idempotent consumer).

## Architecture (hexagonal)

```
domain/        Venue, Zone, Exit, VenueChangedEvent (no framework code)
application/   VenueService and ports: VenueStore, VenueEventOutbox
adapter/in     REST controller
adapter/out    JPA persistence, outbox + Kafka relay
config/        security (JWKS from auth), topic, OpenAPI
```

## Configuration

| Variable | Default |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local PostgreSQL (Supabase in the cloud) |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` |
| `AUTH_JWKS_URI` | `http://localhost:8081/.well-known/jwks.json` |
| `JWT_ISSUER` | `crowdflow-auth` |

## Build and test (no local JDK needed)

```bash
docker run --rm -v "$PWD:/app" -v crowdflow-m2:/root/.m2 -w /app maven:3.9.9-eclipse-temurin-21 mvn -B verify
```
