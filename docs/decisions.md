# Architecture decisions

Short records of the decisions that shape the code. Each one says what was decided, why,
and what it costs. Newest last.

## ADR-1. JWT signed with RS256, validated through JWKS

**Decision.** auth signs access tokens with a private RSA key and publishes the public key at
`/.well-known/jwks.json`. Other services validate tokens locally with that key.

**Why.** Services do not call auth on every request, so auth is not a bottleneck or a single
point of failure for reads. Only auth can issue tokens, because only auth has the private key.

**Cost.** A token cannot be revoked before it expires; the lifetime is kept short (1 hour).
Without a configured key pair, auth generates one at startup, which is fine locally but not
with several replicas (see `JwtProperties`).

## ADR-2. Transactional outbox for venue events

**Decision.** venue saves each change and its `venue.changed` event in the same database
transaction (`outbox_events` table). `OutboxRelay` publishes pending events to Kafka.

**Why.** Writing to the database and to Kafka separately can leave one without the other if the
service fails in between. With the outbox, a change is never saved without its event.

**Cost.** Delivery is at least once: an event can be published twice if the service stops after
sending it and before marking it. Every consumer must ignore an `eventId` it already processed.
Events reach Kafka with a small delay (the relay polls every 2 s).

## ADR-3. No SAGA for now

**Decision.** No SAGA orchestration or choreography is implemented.

**Why.** No current operation changes data in more than one service. Creating a venue, a zone
or a user each touch a single database, so a local transaction is enough (YAGNI).

**When to revisit.** When a business operation must update several services and roll back as
a whole (for example, a future evacuation that books resources in several services). The
outbox of ADR-2 is already the building block a choreographed SAGA would use.

## ADR-4. n8n reacts to events instead of being called

**Decision.** n8n consumes `venue.changed` from Kafka. venue does not know n8n exists.

**Why.** Low coupling: new automations (audit, notifications) are added in n8n without changing
or redeploying venue, and if n8n is down venue keeps working; n8n catches up from its Kafka offset.

**Details.** The audit log uses `event_id` as primary key and `ON CONFLICT DO NOTHING`, which
makes the workflow an idempotent consumer (ADR-2). The notification channel (email or Telegram)
is still to be decided, so those steps are placeholders. Workflows live in git and are imported
on start, so git, not the n8n database, is the source of truth.

## ADR-5. Database per service

**Decision.** Each service owns its database (`auth`, `venue`, and `automation` for n8n). No
service reads another service's tables.

**Why.** Services can change their schema and be deployed independently. Data owned by
another service is obtained through its API or its events.

## ADR-6. One Terraform workspace per Learner Lab account

**Decision.** Infrastructure is spread over several AWS Academy Learner Lab accounts (shared, QA
and Prod accounts). Each account has its own credentials file and Terraform workspace;
`infra/terraform/tf.sh <account> <command>` selects both.

**Why.** Each lab account has a limited budget, so services are spread over several of them.
Separate workspaces keep the state of each account apart, so an apply in one account can never
change another.

**Cost.** Accounts cannot be connected with Transit Gateway, so traffic between accounts goes
over HTTPS through API Gateway. Lab credentials expire every few hours, which is why the
release workflow is manual.

## ADR-7. Maven parent POM now, Turborepo later

**Decision.** Java services share `services/pom.xml` (versions, test stack, coverage rules).
The JavaScript frontends will use Turborepo with pnpm when they start.

**Why.** One command builds and tests every Java service, and versions are defined once.
Turborepo is not added before there is frontend code to manage (YAGNI).
