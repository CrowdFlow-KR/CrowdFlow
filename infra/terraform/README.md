# CrowdFlow infrastructure (Terraform)

Terraform runs in Docker (no local install) against AWS Academy Learner Lab accounts.
The workload is spread over 7 lab accounts: one shared hub, three for QA and three for Prod.

## Accounts

| Account | Learner Lab | Role | Services (planned) | Hub / spoke CIDR |
|---|---|---|---|---|
| `shared` | 194557 | Shared services hub | auth, Kafka, bastion, monitoring | 10.0.0.0/16 |
| `qa-1` / `prod-1` | 194559 / 194562 | Venue and data sources | venue, camera, data-collector | 10.10-11 / 10.40-41 |
| `qa-2` / `prod-2` | 194560 / 194564 | Processing | detection, density, analytics, prediction | 10.20-21 / 10.50-51 |
| `qa-3` / `prod-3` | 194561 / 194568 | Response | evacuation, alert, notification, report, assistant | 10.30-31 / 10.60-61 |

- Each account is one Terraform workspace with its own state (`environments/<env>/terraform.tfstate.d/<account>`).
- CIDRs never overlap, so accounts can be peered later if the lab allows it.
- Inside an account: Hub-and-Spoke with a Transit Gateway (hub = bastion, spoke = workloads).
- Between accounts: the Transit Gateway cannot join different lab accounts, so services call each
  other over HTTPS through the other account's API Gateway, with the JWT from `auth`. These calls
  are protected with Circuit Breaker, Retry and Timeout (CF-82).
- Status: `qa-*` implemented (`environments/qa`). `shared` and `prod-*` are pending (CF-78).

## Credentials (once per lab session)

1. Learner Lab: **Start Lab**, wait for the green dot, **reload the page**, then **AWS Details > AWS CLI > Show**.
2. Copy `accounts/account.env.example` to `accounts/<account>.env` (git-ignored) and paste the three `AWS_*` values.
3. First time only: run `./tf.sh <account> whoami` and set `TF_VAR_aws_account_id` with that number.
   Terraform then refuses to run if the credentials in that file belong to another account.

Credentials expire every ~4 h: paste the three `AWS_*` values again after each lab restart.

## Usage (Git Bash, from `infra/terraform`)

```bash
./tf.sh qa-1 plan -out=qa-1.tfplan
./tf.sh qa-1 apply qa-1.tfplan
./tf.sh qa-1 output test_urls
./tf.sh qa-1 output -raw ssh_via_bastion   # run the printed command where labsuser.pem is
./tf.sh qa-1 destroy                        # at the end of every lab session
```

Promotion: apply QA from the `qa` branch and Prod from `main`. The `dev` branch runs locally with
`docker compose` (repository root).

## Layout

```
tf.sh               wrapper: account -> credentials file + workspace + environment folder
accounts/           <account>.env credentials (git-ignored) and the example file
environments/qa     QA stack; per-account values in accounts.tf
environments/prod   Prod stack (CF-78)
modules/            network, transit-gateway, bastion, load-balancer, ec2, ecs, lambda, api-gateway, ecr
functions/          Lambda sources
```

## Legacy stack

The first QA deploy lives in lab 194557 (now `shared`) in the `default` workspace, with the
credentials in `infra/terraform/.env`. Destroy it once, then remove the `default` entry from
`environments/qa/accounts.tf` and the `.env` file:

```bash
MSYS_NO_PATHCONV=1 docker compose run --rm --entrypoint sh terraform -c \
  'terraform workspace select default && terraform destroy'
```
