# venue service

Venues, zones (capacity, area and alert threshold), exits (people per minute) and the connections
between zones. Every change is published on the Kafka topic `venue.changed` using the Transactional
Outbox pattern. Requirements covered: RF-06, RF-08, RF-09, RF-10 (RF-07 floor plans in S3 comes later).

## Endpoints

| Method | Path | Access |
|---|---|---|
| GET | `/api/venues`, `/api/venues/{id}` | any role |
| POST, DELETE | `/api/venues`, `/api/venues/{id}` | SUPER_ADMIN, VENUE_ADMIN |
| GET | `/api/venues/{id}/zones`, `/api/venues/{id}/zones/{zoneId}` | any role |
| POST | `/api/venues/{id}/zones` | SUPER_ADMIN, VENUE_ADMIN |
| GET | `/api/venues/{id}/exits` | any role |
| POST | `/api/venues/{id}/exits` | SUPER_ADMIN, VENUE_ADMIN |
| GET | `/api/venues/{id}/connections` | any role |
| POST | `/api/venues/{id}/connections` | SUPER_ADMIN, VENUE_ADMIN |
| GET | `/api/venues/{id}/route-check` | any role |

Swagger UI: `http://localhost:8082/swagger-ui.html`. Tokens come from the auth service.

## Rules

- The sum of zone capacities cannot exceed the venue capacity (422).
- `alertOccupancy = ceil(capacity * alertThresholdPercent / 100)`; `maxDensity = capacity / areaSquareMeters` (people per m²).
- An exit belongs to a zone of the same venue; its capacity is in people per minute.
- A connection joins two different zones of the same venue and works both ways; the same pair
  cannot be connected twice (409).
- `route-check` (RF-10) lists the zones with no path to any exit (breadth-first search over the connections).

## Events: `venue.changed`

Key = `venueId` (keeps the order per venue). Value:

```json
{ "eventId": "uuid",
  "type": "VENUE_CREATED | VENUE_DELETED | ZONE_ADDED | EXIT_ADDED | CONNECTION_ADDED",
  "venueId": "uuid", "occurredAt": "ISO-8601", "data": { } }
```

The change and its event are saved in the same transaction (`outbox_events` table). `OutboxRelay` sends pending events every 2 s. Delivery is at-least-once, so consumers must ignore an `eventId` they have already processed (idempotent consumer).

## Architecture (hexagonal)

```
domain/        Venue, Zone, Exit, Connection, RouteCheck, VenueChangedEvent (no framework code)
application/   VenueService and ports: VenueStore, VenueEventOutbox
adapter/in     REST controller
adapter/out    JPA persistence, outbox + Kafka relay
config/        security (JWKS from auth, CORS), topic, OpenAPI
```

## Configuration

| Variable | Default |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local PostgreSQL (RDS PostgreSQL in AWS) |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` (Amazon MSK in the cloud) |
| `AUTH_JWKS_URI` | `http://localhost:8081/.well-known/jwks.json` |
| `JWT_ISSUER` | `crowdflow-auth` |
| `CORS_ALLOWED_ORIGINS` | web (Vite), desktop (`app://crowdflow`) and mobile (Capacitor) origins |

## Build and test

See the root README: `mvn -B verify` in `services/` runs unit and Testcontainers tests.
