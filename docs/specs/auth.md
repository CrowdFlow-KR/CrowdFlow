# auth service

Owns the **user profiles** of CrowdFlow (name, email, role, active flag) and manages the matching
users and role mappings in Keycloak through the Keycloak Admin API. Keycloak issues the tokens.

## Data owned

RDS PostgreSQL `auth`: table `users` (id = Keycloak user id, email, full name, role, active, created_at).
Passwords are never stored here; Keycloak keeps them.

## Endpoints

| Method | Path | Access | Result |
|---|---|---|---|
| GET | `/api/auth/me` | any authenticated user | profile of the token's subject; created on first call |
| GET | `/api/auth/users` | SUPER_ADMIN | page of profiles |
| GET | `/api/auth/users/{id}` | SUPER_ADMIN | one profile, 404 if missing |
| POST | `/api/auth/users` | SUPER_ADMIN | creates the user in Keycloak (temporary password, role), saves the profile, calls n8n WF3 |
| PATCH | `/api/auth/users/{id}` | SUPER_ADMIN | changes role or active flag in Keycloak and in the profile |

Login, refresh and logout move to Keycloak (OIDC authorization code + PKCE). The old `/api/auth/login`,
`/refresh` and `/logout` endpoints stay only for the `local` profile used by docker compose and the
Newman suite, until every client uses Keycloak.

## Outbound calls

| To | Why | Resilience |
|---|---|---|
| Keycloak Admin API | create and update users and role mappings | 3 s timeout, 2 retries on 5xx |
| n8n `POST /webhook/user-onboarding` (WF3) | welcome email | 3 s timeout, circuit breaker; a failure never fails the user creation |

## Acceptance criteria and observable outcome

| # | Criterion | Test | Log / metric |
|---|---|---|---|
| A1 | A request without a token or with a token from another issuer gets 401 | `SecurityIT` | `http_server_requests_seconds_count{status="401"}` |
| A2 | A VENUE_ADMIN calling `/api/auth/users` gets 403 | `UserControllerTest` | status 403 counter |
| A3 | Creating a user creates it in Keycloak with the requested role, and `/me` with that user's token returns it | `KeycloakUserAdminIT` (Testcontainers Keycloak) | log `user.created id=… role=…` |
| A4 | Creating a user still succeeds when n8n is down | `UserOnboardingResilienceTest` (WireMock 503) | `resilience4j_circuitbreaker_state{name="n8n"}` |
| A5 | `/actuator/health` and `/actuator/prometheus` answer 200 | Newman `auth` folder | — |
