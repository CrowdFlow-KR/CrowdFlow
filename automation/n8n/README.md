# n8n: CrowdFlow automation

The services do not know n8n exists: they only publish events on Kafka (`venue.changed` from venue's
transactional outbox, `user.created` from auth) and expose `/actuator/health`. n8n consumes the events and
polls the health endpoints. Adding or changing an automation never touches the service code.

## Workflows

| File | Trigger | What it does |
|---|---|---|
| `workflows/venue-events.json` | Kafka `venue.changed`, consumer group `n8n-venue` | Writes every event to the audit log, then routes it by type |
| `workflows/venue-audit-api.json` | `GET /webhook/venue-audit?venueId=<uuid>` | Returns the audit log (all venues if `venueId` is missing). Used by the e2e tests |
| `workflows/user-onboarding.json` (WF3) | Kafka `user.created`, consumer group `n8n-onboarding` | Records the new user once and prepares the welcome message |
| `workflows/user-onboarding-api.json` | `GET /webhook/user-onboarding?email=<email>` | Returns the onboarding log. Used by the e2e tests |
| `workflows/health-monitor.json` (WF4) | Every minute | `GET /actuator/health` of auth and venue (3 s timeout), writes UP/DOWN, fails the execution when a service is down |
| `workflows/health-monitor-api.json` | `GET /webhook/service-health` | Last check of each service and the failures of the last hour. Used by the e2e tests |

WF1 (alert dispatch from the notification service) arrives with that service.

### user-onboarding (WF3)

```
auth: register user ──commit──> user.created ──> Record onboarding + welcome message (skip duplicates)
```

auth publishes after the registration commits, so a rolled-back registration is never announced (ADR-13).
`user_onboarding.user_id` is the primary key: a repeated event inserts nothing. The welcome message is stored
with the user; the email node is added once the SMTP credentials exist (they will live in n8n, never in git).

### health-monitor (WF4)

```
Every minute ──> Services (auth, venue) ──> GET /actuator/health ──> UP or DOWN ──> Write health log ──> DOWN? ──> Alert (failed execution)
```

The URLs are written into the workflow by `import.sh` from `AUTH_HEALTH_URL` and `VENUE_HEALTH_URL`:
the containers in docker compose, the **monitoring listeners of the internal ALB** in AWS (ports 8081 and
8082, open only to the VPC, so actuator is never published through API Gateway). A refused connection or a
timeout is recorded as DOWN instead of stopping the workflow. Two days of checks are kept.

### venue-events

```
venue.changed ──> Write audit log (skip duplicates) ──> Route by event type ──> VENUE_CREATED: nothing else
                                                                            ├─> ZONE_ADDED:    notify venue manager (channel pending)
                                                                            ├─> EXIT_ADDED:    nothing else
                                                                            ├─> CONNECTION_ADDED: remind to run the route check
                                                                            └─> VENUE_DELETED: notify deletion (channel pending)
```

- **Duplicates.** Kafka delivery is at least once, so the same event can arrive twice.
  `venue_event_audit.event_id` is the primary key and the insert uses `ON CONFLICT DO NOTHING ... RETURNING`:
  a repeated event returns no row and the workflow stops there (idempotent consumer).
- **Business process.** When a zone is added, the venue manager has to review its alert threshold.
  The notification channel (email or Telegram) is not chosen yet, so those steps are placeholders
  (`No Operation` nodes). Replace them with the real node when the channel is decided.

The audit, onboarding and health tables live in the `automation` database (`deploy/local/postgres/automation.sql`),
separate from the databases of the services.

## How it starts

`docker compose up` runs `n8n-import` first (`import.sh`): it creates the Kafka and Postgres
credentials from environment variables, writes the health URLs into a copy of the workflows, imports
them and publishes them. Then `n8n`
starts with the workflows already active. Every start re-imports the files, so **git is the
source of truth**.

Required in `.env`: `N8N_ENCRYPTION_KEY` (see `.env.example`).

## Editing a workflow

1. Open http://localhost:5678 and create the owner account the first time.
2. Change the workflow and save it.
3. Export it back to git:
   ```bash
   docker compose exec n8n n8n export:workflow --id=CfVenueEvents001 --pretty --output=/tmp/wf.json
   docker compose cp n8n:/tmp/wf.json automation/n8n/workflows/venue-events.json
   ```
4. Keep the `id` field and the credential ids (`CfKafkaLocal0001`, `CfPostgresAudit1`): `import.sh` relies on them.
   Never commit credentials: they are created by `import.sh` from the environment.

## Checking that it works

```bash
curl "http://localhost:5678/webhook/venue-audit?venueId=<venue id>"
curl "http://localhost:5678/webhook/user-onboarding?email=<email>"
curl "http://localhost:5678/webhook/service-health"
```

Folder "8. Automation (n8n)" of the Postman collection checks all three, in CI and after every deployment.
