# Contributing

## Branches and promotion

```
feature/CF-XX-short-name ──PR──> dev ──PR──> qa ──PR──> main
                                  │           │           │
                         docker compose   AWS QA      AWS Prod (manual approval)
```

- Create every feature branch from `dev` and name it after its Jira task: `feature/CF-97-keycloak`.
- `qa` deploys to the QA account automatically. `main` deploys to Prod only after the reviewer approves
  the `production` environment.
- Production is promoted in slices (`release/CF-XX-<slice>`, branched from `main`) of at most 100 files,
  so each pull request can be reviewed on its own.
- Nobody pushes to `main` or `qa` directly, and shared branches are never force-pushed.

## Commits

[Conventional Commits](https://www.conventionalcommits.org/) with the Jira key at the end:

```
feat(alert): create an alert when a zone goes over its threshold [CF-98]
fix(venue): reject a connection from a zone to itself [CF-87]
docs(specs): alert and notification specs [CF-98]
```

Types: `feat`, `fix`, `refactor`, `test`, `docs`, `ci`, `build`, `chore`. Keep commits small: one
concern per commit, so the history explains how the change was built.

## Before opening a pull request

| Area | Command (CI runs the same) |
|---|---|
| Java services | `cd services && mvn -B checkstyle:check verify` |
| Frontends | `pnpm turbo run lint typecheck test build` |
| Terraform | `terraform fmt -check -recursive` and `terraform test` in the changed module |

Specification first: a new service or endpoint starts with its spec in `docs/specs/`, with the
acceptance criteria and the test, log line and metric that prove each one.

## Pull requests

- Title in Conventional Commits form with the Jira key.
- Body: what changed, how it was tested, the Jira keys and the file count.
- The `ci-gate`, `Unit tests`, `Functional tests`, `E2E tests` and `Load tests` checks must be green. Pull requests to `main` need the reviewer's approval.
- Add a line under `## [Unreleased]` in `CHANGELOG.md`.

## Pipelines

| Workflow | When | What |
|---|---|---|
| `ci.yml` | pull request to `dev`, `qa`, `main` | Only what changed: Checkstyle/ESLint, the **Unit tests** check (Surefire + Vitest/Jest), the **Functional tests** check (Failsafe + Testcontainers, JaCoCo ≥ 70 % of unit + functional), Terraform fmt/validate/test, SonarQube, security scan. `ci-gate` sums them up |
| `qa-tests.yml` | pull request | The **E2E tests** check (Newman + Playwright) and the **Load tests** check (k6), each on its own docker compose stack |
| `infra.yml` | pull request to `qa` touching infra; manual | Terraform plan against QA; manual plan/apply of QA or Prod |
| `deploy.yml` | push to `qa` / `main`; manual | Build the changed images (`qa-<sha>` / `prod-vX.Y.Z`), retag the rest, `terraform apply`, Newman through the API Gateway. Prod waits for approval |
| `release.yml` | called by `deploy.yml` after Prod | Tag `vX.Y.Z` and publish the GitHub release from `CHANGELOG.md` |
| `apps.yml` | push to `qa` / `main` touching apps; manual | Web build, `.exe`, `.dmg` and APK for that environment, copied to S3 |

### GitHub setup (once)

1. **Environments**: `qa` and `prod` with the secrets `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`,
   `AWS_SESSION_TOKEN` (Learner Lab, renew them after each lab start) and the variables `TF_ACCOUNT`
   (`qa-2`, `prod-1`, ...), `API_URL` (`terraform output api_endpoint`) and optionally `ARTIFACTS_BUCKET`.
2. **Environment `production`**: no secrets, one required reviewer (the professor). It is the approval
   gate of every Prod deployment and Prod apply.
3. **Branch protection** on `main` and `qa`: pull request required, the `ci-gate`, `Unit tests`, `Functional tests`, `E2E tests` and `Load tests` checks required, no
   force pushes. On `main` also one approving review.
4. Optional: repository secrets `SONAR_HOST_URL` and `SONAR_TOKEN` to turn the SonarQube analysis on.

### Releasing

Bump `version` in the root `package.json` and move the `[Unreleased]` entries of `CHANGELOG.md` under
`## [X.Y.Z] - <date>` in the pull request to `main`. After the approved Prod deployment, `release.yml`
creates the `vX.Y.Z` tag and the GitHub release.
