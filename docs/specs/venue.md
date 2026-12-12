# venue service

Owns venues, their zones (with capacity and alert threshold), exits and the connections between zones.
It is the only source of truth for zone capacity.

## Data owned

RDS PostgreSQL `venue`: tables `venues`, `zones`, `exits`, `zone_connections`, `outbox_events`.

## Endpoints

| Method | Path | Access | Result |
|---|---|---|---|
| GET | `/api/venues` | any role | list |
| POST | `/api/venues` | SUPER_ADMIN, VENUE_ADMIN | 201 |
| GET / DELETE | `/api/venues/{venueId}` | any role / SUPER_ADMIN, VENUE_ADMIN | 404 if missing |
| GET / POST | `/api/venues/{venueId}/zones` | any role / SUPER_ADMIN, VENUE_ADMIN | zones with `capacity` and `alertThresholdPercent` |
| GET | `/api/venues/{venueId}/zones/{zoneId}` | any role (also used by alert) | one zone |
| GET / POST | `/api/venues/{venueId}/exits` | any role / SUPER_ADMIN, VENUE_ADMIN | exits |
| GET / POST | `/api/venues/{venueId}/connections` | any role / SUPER_ADMIN, VENUE_ADMIN | zone graph |
| GET | `/api/venues/{venueId}/route-check` | any role | whether every zone reaches an exit |

## Events

Publishes `venue.changed` through the transactional outbox (`OutboxRelay`, polling every second), so a
change is never lost when Kafka is down.

## Acceptance criteria and observable outcome

| # | Criterion | Test | Log / metric |
|---|---|---|---|
| V1 | Creating a zone stores it and writes one outbox row in the same transaction | `VenueServiceTest`, `OutboxIT` | log `outbox.saved type=ZONE_CREATED` |
| V2 | With Kafka down the row stays pending and is published once Kafka is back | `OutboxIT` | `crowdflow_outbox_pending` gauge |
| V3 | An EMERGENCY_OPERATOR cannot create venues (403) | `VenueControllerTest` | status 403 counter |
| V4 | `GET /zones/{zoneId}` answers in under 300 ms at p95 under load | k6 `venue-read.js` | `http_server_requests_seconds` p95 |
| V5 | Health and Prometheus endpoints answer 200 | Newman `venue` folder | — |
