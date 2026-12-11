# Delivery status (audit of 2026-12-09)

Baseline: `origin/dev` at `e1b780d` (PR #9). `main` only holds the first commit, so `dev` is 56 commits and
268 files ahead of it. Every PR to `main` has to be a slice of at most 100 files (see "Production slices").

## Progress on 2026-12-10

Six stacked branches, each merged into `dev` in this order (each pull request lists the one before it):

| Branch | Requirements | What it closes |
|---|---|---|
| `feature/CF-76-private-entry` | 9, 10, 11 | Internal ALB behind an API Gateway VPC link (single entry), ECS tasks in private subnets with VPC endpoints, CPU autoscaling (QA 1-2, Prod 2-6), QA ≠ Prod (AZs, sizes, bastion EIP only in Prod), full `terraform output` inventory |
| `feature/CF-72-remote-state` | 9 | S3 state + DynamoDB lock per account, bootstrapped by CloudFormation; the "state exists → incremental, else bootstrap" logic in `tf.sh` and `ci/init.sh`; `infra.yml` |
| `feature/CF-79-deploy-pipeline` | 7, 8 | `deploy.yml` (QA on push, Prod after `production` approval, only changed images built, `qa-<sha>` / `prod-vX.Y.Z`, Newman after deploy), `release.yml` (SemVer tag + release), `apps.yml` (.exe/.dmg/APK/web to S3), SonarQube step |
| `feature/CF-90-n8n-workflows` | 2 | WF3 user onboarding (`user.created` from auth on Kafka) and WF4 health monitor (every minute, alert on DOWN), with read APIs checked by Newman |
| `feature/CF-92-load-100k` | 15 | `capacity-100k.js` + `load.yml`: 100,000 requests against QA or Prod; gateway limits per environment |
| `feature/CF-93-delivery-docs` | 5, 16 | Mermaid architecture, COSTS, SLA, video checklist, per-service patterns table |

Left out of this delivery on purpose (decision of 2026-12-10): Keycloak (4), alert and notification services
with the saga and Resilience4j (1, 13), web on S3 (3), Prometheus and Grafana (14). Playwright E2E comes once
the full flow exists. Manual steps in GitHub: environments `qa`, `prod`, `production` and branch protection
of `main` ([CONTRIBUTING.md](../CONTRIBUTING.md#github-setup-once)).

## Audit of 2026-12-09

Legend: ✅ done · 🟡 partial · ❌ missing.

## Requirements

| # | Requirement | Current state (evidence) | Gap | Task |
|---|---|---|---|---|
| 1 | 4 independent microservices, one database each | 🟡 2 services: `services/auth` (RDS PostgreSQL), `services/venue` (RDS PostgreSQL). Each has its own RDS instance (`infra/terraform/environments/qa/main.tf`: `auth_db`, `venue_db`). alert (DynamoDB) and notification (PostgreSQL) exist in an earlier, unmerged branch (local tag `archive/alert-notification`), built on RabbitMQ. | alert-service and notification-service are not in `dev`. They must move from RabbitMQ to Kafka, which is the broker venue already uses. | CF-98, CF-99 |
| 2 | n8n in AWS, connected to the 4 services, flow visible | 🟡 n8n on Elastic Beanstalk (`modules/elastic-beanstalk`, `automation/n8n/aws/docker-compose.yml`). Workflows: `automation/n8n/workflows/venue-events.json` (Kafka `venue.changed` → audit log) and `venue-audit-api.json`. | Only venue is connected. Missing: WF1 alert-dispatch (notification), WF3 user-onboarding (auth), WF4 health-monitor (all 4), auto-import on deploy. | CF-90 |
| 3 | Web (S3 + Cloudflare domain, QA and PROD), desktop .exe/.dmg, mobile APK | 🟡 `apps/web` (React + Vite) is served by an EC2 with Nginx behind the ALB (`module "web"`). `apps/desktop` (Electron, electron-builder). `apps/mobile` (Expo SDK 52, RN). | Web must move to an S3 static site per environment, with a bucket named after the Cloudflare hostname. No CI builds of the .exe/.dmg/APK, and none of them is uploaded to S3. Cloudflare hostnames are not defined yet. | CF-100 |
| 4 | Keycloak issues the token used by every app | ❌ auth issues its own RS256 JWT and serves JWKS (`services/auth/.../adapter/out/security`, ADR-1). No Keycloak in the repo. | Keycloak on EC2 (realm `crowdflow`, 3 roles, 3 PKCE clients). Services become resource servers against Keycloak's JWKS. auth keeps user profiles and drives the Keycloak Admin API. Apps log in with OIDC + PKCE. | CF-97 (CF-86 is superseded) |
| 5 | SOLID + patterns documented per service | 🟡 `docs/design-principles.md`, `services/*/README.md`, `docs/decisions.md` (ADR-1..11). | Needs a per-service table (principle/pattern → exact class → why), and the same for alert and notification. | CF-93 |
| 6 | Monorepo, CI builds only what changed | 🟡 Maven parent `services/pom.xml` (modules auth, venue). Turborepo + pnpm (`turbo.json`, `packages/core`, `packages/ui`). `ci.yml` uses `dorny/paths-filter`, but per area (all services together), not per service. | No `libs/platform-common` and no per-service matrix. Shared security/error handling is duplicated in auth and venue. | CF-88 |
| 7 | dev → qa → main, main protected, CHANGELOG, SemVer tag, QA/PROD image tags | 🟡 Branches `dev`, `qa`, `main` exist. `qa` is at PR #5 (behind `dev`). | `main` **not protected** (GitHub API: "Branch not protected"). No `CHANGELOG.md`, no tags, no SemVer. Images are tagged with the SHA only. | CF-66, CF-102 |
| 8 | GitHub Actions pipeline | 🟡 `ci.yml`: concurrency + cancel-in-progress, paths-filter, `mvn verify` (unit + Testcontainers + JaCoCo 70 %), terraform fmt/validate/test, frontend typecheck/test/build, `ci-result` gate. `qa-tests.yml`: Newman + k6 against docker compose. `release.yml`: manual ECR push. | No lint step, no Playwright E2E in CI, no deploy to ECS, no GitHub environment `production` with a reviewer (no environments exist), no artifact upload to S3, no SonarQube step. No repository secrets yet. | CF-79 |
| 9 | Terraform: S3 remote state, outputs, QA ≠ PROD | 🟡 Local state per workspace (`environments/qa/versions.tf`: "S3 backend: CF-72"). `infra/terraform/bootstrap/` is empty. Outputs: API endpoint, ALB DNS, bastion IP, tunnels, ECR. PROD differs from QA in 72 lines: 2 tasks per service, Multi-AZ RDS, backups, deletion protection. | No S3 backend and no `if state exists` logic in a workflow. Outputs lack instance count, subnets, VPC, target groups and security groups. QA and PROD share instance sizes and the AZ count, and both bastions have an EIP. | CF-72, CF-78 |
| 10 | Private subnets, SSH only through the bastion, CORS | 🟡 RDS and ECS in private subnets. SSH ingress only from the hub CIDR (bastion). CORS allow-list in the services' config. The web EC2 sits in a public subnet. | The web EC2 goes away once the web moves to S3. CORS must list the Cloudflare QA/PROD hosts and localhost. | CF-95 |
| 11 | API Gateway → ALB → ECS Fargate with autoscaling; EC2 also used | 🟡 `modules/api-gateway` (HTTP API) → `modules/load-balancer` (ALB, path rules) → `modules/ecs` (Fargate, Spot in QA, rollback). EC2: bastion, web. | No ECS autoscaling policies. The ALB is public instead of internal behind a VPC link. Keycloak, n8n or monitoring on EC2 still to come. | CF-75, CF-76 |
| 12 | RDS databases, secrets in SSM/Secrets Manager | ✅ `modules/database` (RDS, private, encrypted). Passwords and keys in Secrets Manager, injected by ECS (`modules/ecs`, tests in `modules/ecs/tests`). | DynamoDB table for alert and an RDS instance for notification. | CF-98, CF-99 |
| 13 | Circuit breaker + timeout + retry and a saga | ❌ No Resilience4j in `dev`. ADR-3 says "No SAGA for now". The archive has Resilience4j in notification. | alert → venue (CB, 2 s timeout, retry, cached fallback); notification → n8n (CB + timeout); choreographed saga alert ↔ notification with compensation. Replace ADR-3. | CF-82, CF-98, CF-99 |
| 14 | Observability: Micrometer/OTel → Prometheus → Grafana | ❌ Actuator only exposes `health,info` (`services/*/src/main/resources/application.yml`). | Add `micrometer-registry-prometheus`, expose `/actuator/prometheus`, run Prometheus + Grafana (EC2), add a dashboard. | CF-101 |
| 15 | k6 > 100,000 requests, QA saturates and PROD holds | 🟡 `tests/load/auth-login.js`, `venue-read.js` against docker compose (CI). | A 100k+ scenario aimed at a deployed URL, run against QA and PROD, with the summary JSON as an artifact. | CF-92 |
| 16 | Docs: Mermaid architecture, ADRs, yearly cost, SLA, video checklist | 🟡 ADRs in `docs/decisions.md`. ASCII diagram in `infra/terraform/README.md`. | Mermaid diagram, `docs/COSTS.md` (PROD ≥ 2× QA), SLA (p95 < 3 s), `docs/VIDEO_SCRIPT.md`, `docs/specs/*.md` (SDD). | CF-93, CF-102 |

## Jira

| Key | Summary | Jira | Real state |
|---|---|---|---|
| CF-85 | auth service | Done | ✅ in `dev` |
| CF-87 | venue service | Done | ✅ in `dev` |
| CF-94 | align auth and venue (roles, refresh tokens) | To Do | ✅ merged (PR #8); Keycloak still pending |
| CF-95 | web, desktop, mobile | To Do | ✅ merged (PR #9). The Jira summary says Capacitor; the mobile app is React Native (Expo) |
| CF-96 | QA deploy on ECS | To Do | ✅ merged and applied on 2026-12-01. The Jira summary still says Supabase; venue uses RDS |
| CF-88 | Maven parent POM | To Do | 🟡 parent exists, `libs/platform-common` is missing |
| CF-89 / CF-91 / CF-92 | unit+functional / Newman / k6 | To Do | 🟡 in CI against docker compose; not against QA/PROD |
| CF-66 | protect main | To Do | ❌ |
| CF-72 | S3 remote state | To Do | ❌ |
| CF-74 | one EC2 per microservice | To Do | Superseded by ECS Fargate (ADR-9); close as won't do |
| CF-78 | Prod environment | To Do | 🟡 code ready, never applied |
| CF-79 | CI/CD | To Do | 🟡 see requirement 8 |
| CF-82 | Resilience4j | To Do | ❌ |
| CF-86 | Entra ID sign-in | To Do | Superseded by Keycloak |
| CF-90 | n8n workflows | To Do | 🟡 1 of 4 |
| CF-93 | docs | To Do | 🟡 |

New tasks created on 2026-12-09 under the epics CF-40 and CF-41:

| Key | Summary |
|---|---|
| CF-97 | Keycloak identity provider (realm, roles, PKCE clients) |
| CF-98 | alert service (DynamoDB, circuit breaker to venue) |
| CF-99 | notification service and alert saga (email through n8n) |
| CF-100 | web on S3 static hosting and app artifacts in S3 |
| CF-101 | observability (Micrometer, Prometheus, Grafana) |
| CF-102 | release v1.0.0, CHANGELOG, production slices, delivery docs |

## AWS

- Local state `environments/qa/terraform.tfstate.d/qa-1` holds 106 resources from the apply of 2026-12-01
  (3× `db.t3.micro`, 2× `t3.micro`). The lab credentials have expired, so whether they still exist is unverified.
- No GitHub environments or secrets exist yet.

## Decisions in this delivery (differences from the master prompt)

- venue stays on **RDS PostgreSQL**, not Supabase (only AWS services are used).
- The broker is **Kafka on ECS Fargate** behind an internal NLB: venue already uses it, and MSK is blocked in the Learner Lab (ADR-9).
- n8n stays on **Elastic Beanstalk** (it counts as the PaaS requirement). Prometheus/Grafana and Keycloak run on EC2.
- Web moves from the EC2 + Nginx to an **S3 static website** per environment, behind the Cloudflare hostname.
- There is no Cloudflare domain yet. Each web bucket name is a Terraform variable; until the domain exists
  the site is reached at the S3 website endpoint, and the bucket is recreated with the hostname later.
- WF1 alert-dispatch sends **email** (SMTP credentials kept in n8n, never in the repo).
- Production PRs request a review from the professor; the `production` environment requires his approval.
- Mobile is **React Native (Expo)**: the APK is built with `expo prebuild` + Gradle on `ubuntu-latest`, not Capacitor.

## Production slices (PRs to `main`, at most 100 files each)

| # | Slice | Content | Approx. files |
|---|---|---|---|
| 1 | base-ci | root config, `services/pom.xml`, `libs/platform-common`, workflows, CHANGELOG, docs/specs | ~25 |
| 2 | infra-prod | `infra/terraform` modules + prod + bootstrap | ~60 |
| 3 | keycloak-auth | Keycloak config + `services/auth` | ~55 |
| 4 | venue | `services/venue` | ~40 |
| 5 | n8n | `automation/n8n` | ~10 |
| 6 | web | `apps/web` + `packages/*` | ~70 |
| 7 | desktop-mobile | `apps/desktop` + `apps/mobile` | ~30 |
| 8 | alert | `services/alert` | ~35 |
| 9 | notification-saga | `services/notification` + n8n WF1 | ~35 |
| 10 | apps-alerts | alert/notification screens | ~20 |
| 11 | observability-release | monitoring, `tests/load`, docs, version 1.0.0 | ~25 |
