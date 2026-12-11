# Design principles in the code

Where each principle shows up in CrowdFlow, with the files to look at.

## SOLID

**Single responsibility.** Each class has one reason to change.
- `venue/domain/model/Zone.java` only knows the rules of a zone (capacity, threshold, `alertOccupancy`).
- `venue/application/service/VenueService.java` coordinates the use cases; it does not know HTTP, SQL or Kafka.
- `venue/adapter/out/messaging/OutboxRelay.java` only moves pending events from the database to Kafka.
- `auth/adapter/in/web/ApiExceptionHandler.java` only translates domain errors into HTTP answers.

**Open/closed.** New behaviour is added without editing existing code.
- A new reaction to venue events is a new n8n branch or a new Kafka consumer; venue does not change (`automation/n8n/workflows/venue-events.json`).
- A new way of storing users is a new class implementing `UserRepository`.

**Liskov substitution.** Any implementation of a port can replace another.
- The unit tests replace `VenueStore` and `UserRepository` with in-memory versions (`VenueServiceTest`, `AuthServiceTest`) and the services behave the same.

**Interface segregation.** Ports are small and split by client.
- Reads and writes of venue are separate ports: `QueryVenuesUseCase` and `ManageVenuesUseCase`.
- auth splits `AuthenticateUserUseCase` and `RegisterUserUseCase`; `AuthController` only depends on the first one.

**Dependency inversion.** The core defines the interfaces; adapters implement them.
- `application/port/out/PasswordHasher` is implemented by `adapter/out/security/BCryptPasswordHasher`. `AuthService` depends on the interface, never on BCrypt.
- `VenueEventOutbox` is implemented by `OutboxAdapter`; the service does not know there is a table or Kafka behind it.

## DRY (don't repeat yourself)

- `services/pom.xml` defines versions, the test stack, Failsafe and the coverage rule once for every Java service.
- Terraform modules (`infra/terraform/modules/*`) describe a network, an ECS service or an ECR repository once; each environment only passes values. The 13 ECR repositories come from a single `for_each`.
- The JWT claims are built in a single place (`JwtTokenIssuer`).
- Resource-server security, CORS and error answers live once in `services/platform-common`
  (`PlatformSecurityAutoConfiguration`, `RolesClaimConverter`, `CommonProblemHandler`); they used to be copied
  in auth and venue.

## KISS (keep it simple)

- Zone, venue and exit are Java records with validation in the constructor: no builders or factories beyond `create(...)`.
- The outbox relay is a scheduled method with a loop, not a separate CDC platform such as Debezium.
- n8n's duplicate check is a database primary key plus `ON CONFLICT DO NOTHING`, not a cache or a lock.

## YAGNI (you aren't gonna need it)

- No SAGA until an operation spans several services (`docs/decisions.md`, ADR-3).
- The n8n notification channel is a placeholder until the channel is chosen; nothing is built for a channel nobody asked for.

## Low coupling

- Services talk through events (`venue.changed`) or HTTP APIs, never through another service's database (ADR-5).
- venue validates tokens with auth's public key (JWKS) and does not call auth per request (ADR-1).
- venue does not know who consumes its events; n8n can be stopped or replaced without touching venue (ADR-4).

## High cohesion

- Hexagonal layout in each service: `domain/` (rules), `application/` (use cases and ports), `adapter/in` (REST), `adapter/out` (database, Kafka, security), `config/` (wiring). Everything about one concern lives together.
- Each service owns a single business area: auth only knows users and tokens; venue only knows venues, zones and exits.

## Encapsulation

- The domain has no framework code: no JPA, Spring or Jackson annotations in `domain/`. JPA mappings stay in the adapter (`VenueEntities`) and are translated to and from the domain.
- Invariants live inside the objects: an invalid `Zone` or `User` cannot be created (the constructor throws), and `User.roles()` is an immutable copy.
- The password hash never leaves auth: `UserResponse` has no hash field and the JWKS endpoint publishes only the public part of the key.

## Per service: principle or pattern → class → why

### auth

| Principle / pattern | Where (exact class) | Why |
|---|---|---|
| Ports and adapters (hexagonal) | `application/port/in/*UseCase`, `application/port/out/{UserRepository, PasswordHasher, TokenIssuer, RefreshTokenStore, UserEventPublisher}` | The use cases do not know HTTP, JPA, BCrypt, JWT or Kafka; each technology is one adapter |
| Single responsibility | `JwtTokenIssuer` (signs tokens), `BCryptPasswordHasher` (hashes), `ApiExceptionHandler` (errors to HTTP) | One reason to change each |
| Interface segregation | `AuthenticateUserUseCase`, `RegisterUserUseCase`, `ManageUsersUseCase` | `AuthController` only sees login/refresh/logout; `UserController` only sees user management |
| Dependency inversion | `UserManagementService` → `UserEventPublisher` ← `KafkaUserEventPublisher` | The service announces a user without knowing Kafka exists; tests pass a recording fake |
| Strategy | `UserEventsConfig` picks `KafkaUserEventPublisher` or the logging publisher by `crowdflow.events.enabled` | Same use case, different delivery per environment, no `if` in the service |
| Factory method | `User.create(...)`, `RefreshToken.issue(...)` | Invariants (normalized email, at least one role) are checked in one place |
| Repository | `UserPersistenceAdapter`, `RefreshTokenPersistenceAdapter` | Persistence behind a collection-like interface; JPA entities never leave the adapter |
| Observer (after commit) | `KafkaUserEventPublisher` registers a `TransactionSynchronization` | The event is sent only when the registration really committed (ADR-13) |

### venue

| Principle / pattern | Where (exact class) | Why |
|---|---|---|
| Ports and adapters | `application/port/in/{QueryVenuesUseCase, ManageVenuesUseCase}`, `application/port/out/{VenueStore, VenueEventOutbox}` | `VenueService` only coordinates; storage and messaging are adapters |
| Interface segregation (CQRS-lite) | `QueryVenuesUseCase` vs `ManageVenuesUseCase` | Reads and writes evolve separately; read-only clients cannot change data |
| Transactional outbox | `OutboxAdapter` (writes the event in the same transaction), `OutboxRelay` (publishes it) | A change and its event are never out of sync, even if Kafka is down (ADR-2) |
| Factory method | `Venue.create`, `Zone.create`, `Exit.create`, `Connection.create`, `VenueChangedEvent.of` | Each object is valid from birth; ids and timestamps are set in one place |
| Domain service / value object | `RouteCheck.of(zones, exits, connections)` | The "every zone reaches an exit" rule is pure domain logic, tested without Spring |
| Repository | `VenueStoreAdapter` over `VenueJpaRepositories` | The domain records stay free of JPA annotations |
| Idempotent consumer (consumer side) | n8n `venue-events.json`, primary key on `event_id` | At-least-once delivery without duplicate audit entries |

### platform-common (shared by every service)

| Principle / pattern | Where (exact class) | Why |
|---|---|---|
| DRY | `PlatformSecurityAutoConfiguration`, `CommonProblemHandler` | Resource-server security, CORS and RFC 9457 errors are written once (was copied in auth and venue) |
| Open/closed | `PlatformSecurityAutoConfiguration` backs off when a service defines its own `SecurityFilterChain` | A service can extend or replace the defaults without editing the library |
| Adapter | `RolesClaimConverter` | Maps both Keycloak realm roles and auth's `roles` claim to Spring authorities |

### Infrastructure and automation

| Principle / pattern | Where | Why |
|---|---|---|
| Gateway (single entry point) | `modules/api-gateway` with a VPC link to the internal ALB | Throttling, logging and routing in one place (ADR-12) |
| Circuit breaker (deployments) | `deployment_circuit_breaker { rollback = true }` in `modules/ecs` | A release that never gets healthy rolls back by itself |
| Health endpoint monitoring | n8n WF4 `health-monitor.json` | An outage is recorded and alerted within a minute |
| Autoscaling (target tracking) | `aws_appautoscaling_policy.cpu` in `modules/ecs` | Capacity follows the load; Prod 2-6 tasks |

## How the tests enforce them

- Unit tests run the use cases with in-memory adapters, which only works because of dependency inversion.
- `@WebMvcTest` tests check the HTTP contract (status codes, `ProblemDetail`) separately from the use cases.
- JaCoCo fails the build below 70% coverage of `application` and `domain`, where the rules live.
