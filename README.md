# CrowdFlow

Crowd monitoring and evacuation support for large venues (stadiums, malls, campuses).
Cameras estimate how many people are in each zone of a venue; when a zone gets close to its
limit, CrowdFlow raises alerts and guides the evacuation.

The system is planned as 13 microservices on AWS. This repository is the monorepo for all of them.
Implemented so far: **auth**, **venue**, the **n8n** automation of venue events, and the web,
desktop and mobile apps for both services.

## Repository layout

```
services/            Java microservices (Maven multi-module, parent services/pom.xml)
  auth/              users, roles, RS256 JWT and JWKS
  venue/             venues, zones, exits; publishes venue.changed (transactional outbox)
  <others>/          planned services (empty for now)
automation/n8n/      n8n workflows (consume venue.changed, audit log)
apps/                web (React + Vite), desktop (Electron), mobile (React Native / Expo)
packages/core/       models and view models (MVVM), shared by every app
packages/ui/         React DOM views, shared by web and desktop
infra/terraform/     AWS infrastructure, one Terraform workspace per Learner Lab account
deploy/local/        files used by docker compose (database init)
tests/e2e/           Postman collection, run with Newman
tests/load/          k6 load tests
docs/                architecture decisions and design principles
.github/workflows/   CI, QA tests and release
```

## Run locally

Requirements: Docker Desktop. No local JDK, Maven or Node is needed.

```bash
cp .env.example .env        # set ADMIN_PASSWORD and N8N_ENCRYPTION_KEY (openssl rand -hex 32)
docker compose up -d --build --wait
```

| What | URL |
|---|---|
| auth (Swagger) | http://localhost:8081/swagger-ui.html |
| venue (Swagger) | http://localhost:8082/swagger-ui.html |
| n8n | http://localhost:5678 |
| n8n audit log | http://localhost:5678/webhook/venue-audit |

Log in with `POST /api/auth/login` using `ADMIN_EMAIL` / `ADMIN_PASSWORD` from `.env`, then send
`Authorization: Bearer <token>` to venue.

## Frontend (web, desktop, mobile)

Requirements: Node 22+ and pnpm (`corepack enable`). Turborepo runs each task in dependency order.

```bash
pnpm install
pnpm dev:web                 # http://localhost:5173, against the services of docker compose
pnpm dev:desktop             # Electron window
pnpm dev:mobile              # Expo dev server (Android emulator or Expo Go)
pnpm ci                      # typecheck + unit tests + build of every package
```

See [apps/README.md](apps/README.md) for the architecture, the desktop installer, the mobile build and
how to point the apps at AWS QA.

## Tests

| Type | Tool | Where | Command |
|---|---|---|---|
| Unit | JUnit 5, Mockito, `@WebMvcTest` | `services/*/src/test/**/*Test.java` | `mvn -B test` |
| Functional | Testcontainers (PostgreSQL, Kafka) | `services/*/src/test/**/*IT.java` | `mvn -B verify` |
| End-to-end | Postman + Newman | `tests/e2e/` | see [tests/e2e/README.md](tests/e2e/README.md) |
| Load | k6 | `tests/load/` | see [tests/load/README.md](tests/load/README.md) |
| Frontend unit | Vitest, Jest (jest-expo), Testing Library | `packages/*/test/`, `apps/mobile/test/` | `pnpm test` |

Unit and functional tests, from `services/`, without installing Java:

```bash
docker run --rm -v /var/run/docker.sock:/var/run/docker.sock \
  -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal \
  -v "$PWD:/app" -v crowdflow-m2:/root/.m2 -w /app \
  maven:3.9.9-eclipse-temurin-21 mvn -B verify
```

`mvn verify` fails if line coverage of the `application` and `domain` packages is below 70%
(JaCoCo report in `services/<service>/target/site/jacoco/index.html`).
In Git Bash on Windows, set `MSYS_NO_PATHCONV=1` before `docker run` commands.

## Branches and CI/CD

| Branch | Environment | On pull request |
|---|---|---|
| `dev` | local docker compose | all checks below |
| `qa` | AWS QA | all checks below |
| `main` | AWS Prod | all checks below |

Every pull request shows one check per kind of test: **Unit tests**, **Functional tests** (both in `ci.yml`,
with coverage), **E2E tests** (Newman + Playwright) and **Load tests** (k6), both in `qa-tests.yml` against
the full stack. Each check writes its results to the run summary. `ci.yml` also runs lint, Terraform
fmt/validate/test and the security scan (Gitleaks + Trivy).

Work goes `feature/CF-<ticket>-<name>` → `dev` → `qa` → `main`, always through pull requests.
A push to `qa` deploys QA (`deploy.yml`); a push to `main` deploys Prod after the reviewer approves the
`production` environment, then `release.yml` tags `vX.Y.Z`. `infra.yml`, `apps.yml` and `load.yml` cover
Terraform, the installable apps and the 100,000-request test. Details and the one-time GitHub setup:
[CONTRIBUTING.md](CONTRIBUTING.md#pipelines).

## Documentation

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): Mermaid diagrams of an environment and of the pipeline
- [docs/decisions.md](docs/decisions.md): architecture decisions ADR-1..13 (outbox, n8n, JWT, private entry, events)
- [docs/design-principles.md](docs/design-principles.md): SOLID, DRY, KISS/YAGNI and a per-service table of patterns with the exact classes
- [docs/COSTS.md](docs/COSTS.md): yearly cost of QA and Prod · [docs/SLA.md](docs/SLA.md): service levels and how they are measured
- [docs/VIDEO_SCRIPT.md](docs/VIDEO_SCRIPT.md): evidence checklist for the QA and Prod videos · [docs/STATUS.md](docs/STATUS.md): delivery status
- [services/auth/README.md](services/auth/README.md), [services/venue/README.md](services/venue/README.md)
- [automation/n8n/README.md](automation/n8n/README.md)
- [apps/README.md](apps/README.md)
- [infra/terraform/README.md](infra/terraform/README.md)
