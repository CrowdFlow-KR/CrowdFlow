# End-to-end tests (Postman / Newman)

`CrowdFlow.postman_collection.json` runs a full user journey against the running stack
(auth, venue, Kafka, n8n). Requests must run in order: each one saves the tokens and ids
the next ones need (`adminToken`, `viewerToken`, `venueId`, `zoneId`).

| Folder | Checks |
|---|---|
| 0. Health | auth and venue are UP |
| 1. Auth | SUPER_ADMIN login, refresh rotation, reused refresh token closes every session (401), logout, wrong password (401), invalid body (400), `/me`, JWKS |
| 2. Users | create EMERGENCY_OPERATOR, duplicate and weak password rejected, operator cannot manage users (403), list users, disable a user (then login is 401), Super Admin cannot disable themselves (422) |
| 3. Venues | create, list, get, unknown (404), capacity 0 (400) |
| 4. Zones | two zones with area (`alertOccupancy`, `maxDensity`), missing area (400), over venue capacity (422), threshold 150 (400) |
| 5. Exits | create with people per minute, list, unknown zone rejected |
| 5b. Connections | route check fails while a zone is isolated, connect zones, duplicate (409), self connection (400), route check passes |
| 6. Roles | EMERGENCY_OPERATOR reads (200) but cannot configure (403), no token (401), tampered token (401) |
| 7. Cleanup | delete the venue (204), then it is gone (404) |
| 8. Automation (n8n) | n8n consumed the six `venue.changed` events of the run, once each |

Errors are checked as `application/problem+json` (RFC 9457).

## Run

```bash
docker compose up -d --build --wait
docker run --rm -v "$PWD/tests/e2e:/etc/newman" postman/newman:6.1.3-alpine run CrowdFlow.postman_collection.json \
  -e CrowdFlow-Local.postman_environment.json --env-var adminPassword="$ADMIN_PASSWORD" \
  --env-var authUrl=http://host.docker.internal:8081 \
  --env-var venueUrl=http://host.docker.internal:8082 \
  --env-var n8nUrl=http://host.docker.internal:5678
```

On Linux (GitHub Actions) add `--network host` and use `localhost` instead of `host.docker.internal`.
In Git Bash on Windows, set `MSYS_NO_PATHCONV=1` first.

## Postman app

Import both files into the team workspace, select the **CrowdFlow Local** environment and set
`adminPassword` as the *current value* only (it is a secret and must not be shared).
After changing the collection in Postman, export it (Collection v2.1) over this file so CI runs the same version.
