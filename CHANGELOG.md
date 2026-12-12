# Changelog

All notable changes to CrowdFlow are recorded here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/). Each release is a `vX.Y.Z` tag on `main`, created by
`.github/workflows/release.yml`. Jira keys link every entry to its task.

## [Unreleased]

## [1.0.0] - 2026-12-13

### Added
- Shared library `services/platform-common`: resource-server security that accepts Keycloak realm roles
  and the auth service's `roles` claim, CORS limited to the configured origins, RFC 9457 errors and the
  Prometheus registry (CF-88).
- Checkstyle lint for the Java modules and ESLint for the frontends; CI blocks a PR on any violation (CF-88).
- Per-service CI matrix: only the services that changed are linted, built and tested; a change to the
  shared parts rebuilds all of them. The `ci-gate` job is the single required check (CF-88).
- `/actuator/prometheus` on auth and venue (CF-101).
- Service specifications in `docs/specs/` with acceptance criteria and observable outcomes (CF-97, CF-98, CF-99).
- Delivery audit `docs/STATUS.md` (CF-60).
- API Gateway reaches an internal ALB through a VPC link; ECS tasks run in private subnets and pull images
  through VPC endpoints (CF-76, ADR-12).
- CPU target-tracking autoscaling per microservice: QA 1-2 tasks, Prod 2-6 (CF-75).
- Terraform state in S3 with a DynamoDB lock per lab account, bootstrapped by CloudFormation when missing;
  `infra.yml` plans QA on pull requests and applies QA or Prod by hand (CF-72).
- `deploy.yml`: QA on push to `qa`, Prod on push to `main` after the `production` approval; only changed
  images are built (`qa-<sha>`, `prod-vX.Y.Z`), the rest are retagged; Newman runs through the API Gateway
  after every deployment (CF-79).
- `release.yml` tags `vX.Y.Z` and publishes the GitHub release from this file; `apps.yml` builds the web,
  `.exe`, `.dmg` and APK per environment and copies them to S3 (CF-79, CF-102).
- auth publishes `user.created` on Kafka after a registration commits (CF-90, ADR-13).
- alert service on DynamoDB: head counts open WARNING or CRITICAL alerts, one active alert per zone;
  zone capacities come from venue through a circuit breaker with timeout, retry and cached fallback (CF-98, CF-82, ADR-14).
- notification service on PostgreSQL and the choreographed alert saga over Kafka: `alert.created` →
  n8n WF1 → `notification.sent` / `notification.failed` (compensation); n8n calls with timeout, retry and
  circuit breaker (CF-99, CF-82, ADR-15).
- Crowd alerts section on the venue page of the web, desktop and mobile apps (CF-98).
- Playwright browser test of the whole alert flow, Gitleaks and Trivy security scan, k6 load test of the
  alert path; all of them run on every pull request (CF-103, CF-104, CF-92).
- main is filled part by part: CI skips the parts a branch does not contain yet, and Prod is deployed only
  once the whole system is in `main` (CF-105).

- n8n WF3 user onboarding (welcome message per new user) and WF4 health monitor (auth and venue every
  minute, alert on DOWN), with read APIs checked by Newman. The internal ALB has a VPC-only monitoring
  listener per service for them (CF-90).
- Capacity test `tests/load/capacity-100k.js` and the manual `load.yml` workflow: 100,000 requests through the
  API Gateway of QA or Prod, SLA thresholds, summary kept as an artifact. API Gateway limits per environment
  (QA 50 req/s, Prod 1,000 req/s) (CF-92).
- `terraform output` inventory: VPCs, subnets, security groups, target groups, instances and task counts (CF-78).

### Changed
- ADR-3 ("no SAGA for now") is superseded by ADR-15.
- venue uses the shared security configuration instead of its own `SecurityConfig` (CF-88).
- Prod differs from QA in size: 3 AZs, bigger tasks, instances and databases, bastion Elastic IP only in
  Prod (CF-78).

## [0.1.0] - 2026-12-01 (QA only, not released to main)

### Added
- auth service: users, roles (SUPER_ADMIN, VENUE_ADMIN, EMERGENCY_OPERATOR), RS256 JWT with JWKS,
  rotating refresh tokens (CF-85, CF-94).
- venue service: venues, zones, exits, zone graph and `venue.changed` through a transactional outbox (CF-87, CF-94).
- n8n workflow that keeps an audit log of venue events (CF-90).
- Web (React + Vite), desktop (Electron) and mobile (React Native / Expo) apps on a shared MVVM core (CF-95).
- Terraform for QA and Prod: VPCs, bastion, ALB, API Gateway, ECS Fargate, RDS, Kafka on ECS,
  n8n on Elastic Beanstalk, ECR (CF-61, CF-71, CF-73, CF-75, CF-76, CF-80, CF-81, CF-96).
- CI with unit, functional (Testcontainers), end-to-end (Newman) and load (k6) tests (CF-88, CF-89, CF-91, CF-92).

[Unreleased]: https://github.com/CrowdFlow-KR/CrowdFlow/compare/main...dev
