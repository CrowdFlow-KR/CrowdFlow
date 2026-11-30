# auth service

Login, users and roles for CrowdFlow. Issues RS256 access tokens that the other services validate locally with the public key published at `/.well-known/jwks.json`.

## Endpoints

| Method | Path | Access |
|---|---|---|
| POST | `/api/auth/login` | public |
| GET | `/api/auth/me` | any role |
| POST | `/api/auth/users` | ADMIN |
| GET | `/.well-known/jwks.json` | public |
| GET | `/actuator/health` | public |

Swagger UI: `http://localhost:8081/swagger-ui.html`

## Architecture (hexagonal)

```
domain/        User, Role, domain exceptions (no framework code)
application/   use cases (AuthService) and ports: UserRepository, PasswordHasher, TokenIssuer
adapter/in     REST controllers
adapter/out    JPA persistence, BCrypt hasher, JWT issuer
config/        Spring wiring: security, keys, admin bootstrap
```

## Configuration

| Variable | Default | Notes |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local PostgreSQL | RDS PostgreSQL in the cloud |
| `JWT_ISSUER` | `crowdflow-auth` | must match the services that validate tokens |
| `JWT_TTL` | `PT1H` | access token lifetime |
| `JWT_PRIVATE_KEY`, `JWT_PUBLIC_KEY` | empty | RSA PEM pair. Empty = ephemeral key (local only) |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | empty | first ADMIN, created only when there are no users |

## Build and test (no local JDK needed)

```bash
docker run --rm -v "$PWD:/app" -v crowdflow-m2:/root/.m2 -w /app maven:3.9.9-eclipse-temurin-21 mvn -B verify
```

Microsoft Entra ID sign-in is tracked in CF-86.
