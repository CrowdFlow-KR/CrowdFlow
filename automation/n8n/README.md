# n8n: venue automation

n8n belongs to the venue domain, but the venue service does not know it exists:
venue only publishes `venue.changed` events (through its transactional outbox), and n8n
consumes them. Adding or changing an automation never touches the service code.

## Workflows

| File | Trigger | What it does |
|---|---|---|
| `workflows/venue-events.json` | Kafka `venue.changed`, consumer group `n8n-venue` | Writes every event to the audit log, then routes it by type |
| `workflows/venue-audit-api.json` | `GET /webhook/venue-audit?venueId=<uuid>` | Returns the audit log (all venues if `venueId` is missing). Used by the e2e tests |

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

The audit table lives in the `automation` database (`deploy/local/postgres/automation.sql`),
separate from the databases of the services.

## How it starts

`docker compose up` runs `n8n-import` first (`import.sh`): it creates the Kafka and Postgres
credentials from environment variables, imports both workflows and publishes them. Then `n8n`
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
```
