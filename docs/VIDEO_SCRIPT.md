# Video checklist

What to show in the QA video and again in the Prod video. Each line says where the evidence comes from.
Record QA first (push to `qa`), then Prod after the professor approves the `production` environment.

## 1. Infrastructure

- [ ] `./tf.sh <account> apply` (or the `Infrastructure` workflow) finishing without errors.
- [ ] `./tf.sh <account> output`: `api_endpoint`, `alb` (internal), `vpcs`, `subnets`, `security_groups`,
      `target_groups`, `instances` (IPs and count) and `ecs_services` (tasks and autoscaling range).
- [ ] The state in S3: the `crowdflow-tfstate-<account id>` bucket and its `env:/<account>/...` key.
- [ ] QA vs Prod: 2 vs 3 AZs, 1-2 vs 2-6 tasks, bastion without and with Elastic IP (README table).

## 2. Pipeline

- [ ] A pull request with the `ci-gate` check green: only the changed services built, lint, unit and
      functional tests, Terraform tests, SonarQube (or its warning).
- [ ] The `Deploy` run: images job (only what changed), retag, `terraform apply`, Newman green.
- [ ] Prod only: the run waiting for approval in `production`, then approved.
- [ ] ECR: `crowdflow/auth` with the tag `qa-<sha>` (QA) or `prod-vX.Y.Z` (Prod).
- [ ] Prod only: the `vX.Y.Z` tag and the GitHub release with the CHANGELOG notes.

## 3. Running system

- [ ] ECS: the auth and venue services with their running tasks; the autoscaling policy (CPU 60-70 %).
- [ ] `docker logs` of the web container on the EC2, through the bastion (`ssh_via_bastion` output).
- [ ] A database through the SSH tunnel (`auth_db_tunnel` output) and `psql`: the users table.
- [ ] Postman (or the Newman report): login, create a venue, list venues, all through the API Gateway.
- [ ] Calling the ALB directly from the internet fails: it is internal (only the gateway reaches it).

## 4. Automation (n8n)

- [ ] n8n executions list: `WF2 venue events`, `WF3 user onboarding`, `WF4 health monitor`.
- [ ] Create a user in the web app → `GET /webhook/user-onboarding?email=<email>` shows the welcome message.
- [ ] `GET /webhook/service-health`: auth and venue UP. Stop the venue service (desired count 0) → the next
      minute WF4 records DOWN and the execution fails in red. Restore it.

## 5. Apps

- [ ] Web app on its URL, logging in.
- [ ] Desktop app (`.exe` from the `Apps` workflow) running against this environment.
- [ ] Android APK installed on a phone, logging in.

## 6. Load

- [ ] `Load test` workflow with 100,000 requests: QA saturates (429s, p(95) over 3 s), Prod holds the SLA.
      Show the workflow summary table and the `capacity-<env>.json` artifact.
- [ ] Prod only: ECS scaling out during the test (desired tasks going above 2).

## 7. Clean up

- [ ] `./tf.sh <account> destroy` at the end of the session (the state bucket stays).
