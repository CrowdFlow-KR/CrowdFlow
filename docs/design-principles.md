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
- Known repetition: the `roles` → authorities converter is copied in the `SecurityConfig` of auth and venue.
  With two services a shared library is not worth it yet; when a third Java service needs it,
  it moves to a shared `services/common-security` module.

## KISS (keep it simple)

- Zone, venue and exit are Java records with validation in the constructor: no builders or factories beyond `create(...)`.
- The outbox relay is a scheduled method with a loop, not a separate CDC platform such as Debezium.
- n8n's duplicate check is a database primary key plus `ON CONFLICT DO NOTHING`, not a cache or a lock.

## YAGNI (you aren't gonna need it)

- No SAGA until an operation spans several services (`docs/decisions.md`, ADR-3).
- No Turborepo until there is frontend code (ADR-7).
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

## How the tests enforce them

- Unit tests run the use cases with in-memory adapters, which only works because of dependency inversion.
- `@WebMvcTest` tests check the HTTP contract (status codes, `ProblemDetail`) separately from the use cases.
- JaCoCo fails the build below 70% coverage of `application` and `domain`, where the rules live.
