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
- The `ci-gate` check must be green. Pull requests to `main` need the reviewer's approval.
- Add a line under `## [Unreleased]` in `CHANGELOG.md`.
