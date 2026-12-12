# auth service

Login, sessions, users and roles for CrowdFlow. Issues RS256 access tokens that the other services
validate locally with the public key published at `/.well-known/jwks.json`.
Requirements covered: RF-01, RF-03, RF-04, RF-05 (RF-02 Microsoft Entra ID is CF-86).

## Roles (RF-04)

| Role | Can |
|---|---|
| `SUPER_ADMIN` | manage users and roles; configure any venue |
| `VENUE_ADMIN` | configure venues, zones, exits and connections |
| `EMERGENCY_OPERATOR` | read venues; later: heat map, alerts, emergency mode |

## Endpoints

| Method | Path | Access |
|---|---|---|
| POST | `/api/auth/login` | public. Returns an access token (15 min) and a refresh token (7 days) |
| POST | `/api/auth/refresh` | public, with a refresh token. Returns new tokens; the old refresh token stops working |
| POST | `/api/auth/logout` | public, with a refresh token. Ends that session |
| GET | `/api/auth/me` | any role |
| GET, POST | `/api/auth/users` | SUPER_ADMIN |
| GET, PATCH | `/api/auth/users/{id}` | SUPER_ADMIN. PATCH changes `fullName`, `roles` or `active` |
| GET | `/.well-known/jwks.json` | public |
| GET | `/actuator/health` | public |

Swagger UI: `http://localhost:8081/swagger-ui.html`

## Session rules

- Refresh tokens are random (256 bits) and stored only as a SHA-256 hash.
- Each refresh rotates the token. If an already used refresh token comes back (likely stolen),
  every session of that user is closed.
- Disabling a user closes every session at once; a disabled user cannot log in or refresh.
- A Super Admin cannot disable their own account or remove their own `SUPER_ADMIN` role (422).

## Architecture (hexagonal)

```
domain/        User, Role, RefreshToken, domain exceptions (no framework code)
application/   AuthService (sessions), UserManagementService (users) and ports:
               UserRepository, RefreshTokenStore, PasswordHasher, TokenIssuer
adapter/in     REST controllers
adapter/out    JPA persistence, BCrypt hasher, JWT issuer
config/        Spring wiring: security and CORS, keys, Super Admin bootstrap
```

## Configuration

| Variable | Default | Notes |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local PostgreSQL | RDS PostgreSQL in the cloud |
| `JWT_ISSUER` | `crowdflow-auth` | must match the services that validate tokens |
| `JWT_TTL` | `PT15M` | access token lifetime |
| `JWT_REFRESH_TTL` | `P7D` | refresh token lifetime |
| `JWT_PRIVATE_KEY`, `JWT_PUBLIC_KEY` | empty | RSA PEM pair. Empty = ephemeral key (local only) |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | empty | first SUPER_ADMIN, created only when there are no users |
| `CORS_ALLOWED_ORIGINS` | web, desktop and mobile origins | comma separated |

## Build and test

See the root README: `mvn -B verify` in `services/` runs unit and Testcontainers tests.
