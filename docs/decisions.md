# Architecture decisions

Short records of the decisions that shape the code. Each one says what was decided, why,
and what it costs. Newest last.

## ADR-1. JWT signed with RS256, validated through JWKS

**Decision.** auth signs access tokens with a private RSA key and publishes the public key at
`/.well-known/jwks.json`. Other services validate tokens locally with that key.

**Why.** Services do not call auth on every request, so auth is not a bottleneck or a single
point of failure for reads. Only auth can issue tokens, because only auth has the private key.

**Cost.** An access token cannot be revoked before it expires, so it lives only 15 minutes;
sessions continue with refresh tokens (ADR-8).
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

## ADR-3. No SAGA for now (superseded by ADR-15)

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

## ADR-7. Maven parent POM for Java, Turborepo with pnpm for the frontends

**Decision.** Java services share `services/pom.xml` (versions, test stack, coverage rules).
The frontends are a pnpm workspace (`apps/*`, `packages/*`) driven by Turborepo.

**Why.** One command builds and tests every Java service, and versions are defined once.
Turborepo runs typecheck, tests and builds in dependency order (core, then ui, then the apps) and
skips what did not change. It was added with the first frontend code, not before (YAGNI).

## ADR-8. Rotating refresh tokens, stored as hashes

**Decision.** Login returns a short access token (15 min) and an opaque refresh token (7 days).
Each refresh returns a new refresh token and invalidates the old one. Only the SHA-256 hash of a
refresh token is stored.

**Why.** RF-05 asks for logout and session renewal. Stateless JWTs cannot be revoked, so they are
kept short, and the revocable part (the refresh token) lives in the auth database. Rotation makes
a stolen refresh token detectable: when an already used token comes back, every session of that
user is closed. Hashing means a leaked table gives no working tokens.

**Cost.** One database write per login and per refresh.

## ADR-9. Data lives in managed AWS services; containers only run our code

**Decision.** In AWS, the microservices run as containers on ECS Fargate, and everything that
keeps state uses a managed service:

| Kind | Service | Microservices |
|---|---|---|
| Relational | RDS PostgreSQL | auth, venue, notification, data-collector |
| Relational read model | Aurora PostgreSQL | analytics |
| Key-value | DynamoDB | camera, prediction, alert, report, assistant |
| Cache | ElastiCache Redis | density |
| History | S3 + Athena | data-collector |
| Messaging | Kafka (Amazon MSK where allowed; an ECS Fargate container in the Learner Lab), Amazon MQ (RabbitMQ) | all |
| Secrets | Secrets Manager | all |

n8n runs on Elastic Beanstalk. docker compose (PostgreSQL, Kafka and n8n in containers) is only
for local development and CI tests.

**Why.** Backups, patching, failover and encryption at rest come with the managed service instead
of being our job. auth and venue are relational because they need unique constraints and
transactions (the outbox of ADR-2 is written in the same transaction as the change).

**Allowed engines.** Only DynamoDB, PostgreSQL and MongoDB are allowed, so venue moved from
Supabase (first chosen as the PaaS of requirement 6) to RDS PostgreSQL. How requirement 6 (a PaaS)
is met is still to be confirmed with the engineer; Elastic Beanstalk (n8n) is the candidate.

**Kafka in the Learner Lab.** The lab denies every Amazon MSK call, so QA runs the same
`apache/kafka` image as docker compose as a single-broker ECS service behind an internal Network Load Balancer (Cloud Map is also blocked).
Its storage is ephemeral; nothing is lost on a restart because venue keeps each event in its outbox
(ADR-2) and topics are created again on first use.

**Instances.** Each relational service gets its own small RDS instance (`db.t3.micro`), in QA too:
the database name is created with the instance, so no extra tooling is needed to create databases,
and each service stays fully independent (ADR-5).

## ADR-10. Roles follow the use case diagram

**Decision.** Three roles: `SUPER_ADMIN` (users and everything else), `VENUE_ADMIN` (configures
venues) and `EMERGENCY_OPERATOR` (monitors and reacts). Configuration endpoints accept
SUPER_ADMIN and VENUE_ADMIN; every role can read.

**Why.** They are the actors of the use case diagram and RF-04. The first version used generic
ADMIN/OPERATOR/VIEWER roles; Flyway migration V2 of auth maps them (ADMIN to SUPER_ADMIN,
OPERATOR and VIEWER to EMERGENCY_OPERATOR).

## ADR-11. MVVM frontends: one UI for web, desktop and mobile

**Decision.** The frontends follow MVVM. `packages/core` holds the **models** (API types, HTTP client,
session, repositories) and the **view models** (one per screen: state plus commands, no React).
`packages/ui` holds the **views** for web and desktop (React DOM), and `apps/mobile` the native views
(React Native with Expo). Views only render the view model state and call its commands. Each app only
supplies its backend URLs and where to keep the refresh token.

**Why.** Requirement 16 asks for MVVM in the frontend. The view models hold every rule (validation,
role checks, token renewal), so they are tested with plain unit tests, and the three platforms
cannot drift apart. Mobile uses React Native instead of a web view in a native shell (Capacitor): native
components, navigation and secure storage, with the same view models. The desktop app is an Electron
application with a native menu, shortcuts, single instance and an installer, rendering the web views.

**Security.** The access token lives only in memory. The refresh token is stored per platform:
localStorage on the web, encrypted with the OS keychain (Electron `safeStorage`) on desktop and in the
iOS Keychain / Android Keystore (`expo-secure-store`) on mobile. Electron runs with `contextIsolation` and `sandbox`, serves the
UI from `app://crowdflow` (an origin allowed in CORS, unlike `file://`) and exposes only three
token calls to the page.

## ADR-12. API Gateway is the only entry point: internal ALB behind a VPC link

**Decision.** The ALB is internal and lives in the private subnets. API Gateway (HTTP API) reaches it through
a VPC link. The ECS tasks run in the private subnets without a public IP; ECR, CloudWatch Logs, Secrets Manager
and S3 are reached through VPC endpoints instead of a NAT Gateway.

**Why.** With a public ALB anyone could skip the gateway, and with it the throttling and the access log.
Requirement 10 also asks for containers in private subnets. A NAT Gateway costs about USD 33 a month per AZ
and is not available in the Learner Lab; four interface endpoints in one AZ cost about USD 29 a month in QA,
and the S3 gateway endpoint is free.

**Trade-off.** Kafka and n8n still pull public images (Docker Hub), so they stay in the public subnets with
security groups that only accept traffic from the services. `private_entry = false` restores the public ALB
as a fallback.

## ADR-13. auth announces new users on Kafka after commit, without an outbox

**Decision.** auth publishes `user.created` on Kafka (key: user id) from a transaction synchronization that
runs after the registration commits. n8n consumes it (WF3, user onboarding). There is no outbox: if the
broker is down the event is lost and only logged.

**Why.** auth runs in a private subnet and cannot reach n8n's public URL, while both already share Kafka.
Publishing after commit means a rolled-back registration is never announced. The onboarding email is not
critical and the user exists either way, so at-most-once delivery is acceptable here; venue's events, which
feed the audit log, keep the transactional outbox (ADR-2).

## ADR-14. Timeouts, retry and circuit breaker on synchronous calls

**Decision.** Every synchronous call from one of our services to another system goes through
Resilience4j: a connect and read timeout, a retry with a fixed wait, and a circuit breaker. Two calls
exist: alert → venue (zone capacities) and notification → n8n (send the alert). Each has a fallback:
alert uses the last capacities it read for the zone; notification answers `notification.failed`.

**Why.** Without a timeout a slow dependency holds threads until the caller falls over too (cascading
failure). Retry covers short blips; the breaker stops hammering a dependency that is down and fails
fast, so the fallback answers at once. Errors that retrying cannot fix (404 from venue, an open
breaker) are not retried.

**Values.** venue: 2 s read, 3 attempts / 200 ms, breaker 50% of 10 calls, 15 s open. n8n: 3 s read,
3 attempts / 500 ms, breaker 50% of 10 calls, 30 s open. They are in each `application.yml` and the
breaker state is at `/actuator/circuitbreakers`.

## ADR-15. Choreographed saga between alert and notification

**Decision.** Raising an alert and notifying it is a choreographed saga over Kafka: alert saves the
alert and publishes `alert.created`; notification sends it through n8n and answers
`notification.sent` or `notification.failed`; alert records the answer. `notification.failed` is the
compensation: the alert stays open with `notificationStatus = FAILED`, visible to the operator.

**Why.** The operation now spans two services and two databases (DynamoDB and PostgreSQL), so a local
transaction cannot cover it (the case ADR-3 left open). Choreography fits two steps without a central
orchestrator; each service keeps its own data. Kafka gives at-least-once delivery, so notification is an
idempotent consumer (one delivery per `alertId`) and alert ignores repeated answers.

**Trade-off.** The state is eventually consistent: for a moment the alert is PENDING. The web shows it
("Notifying…") and the Playwright and Newman tests wait for the final state.

