# Yearly cost: QA vs Prod

Estimate of running each environment 24/7 for a year in `us-east-1`, from the resources Terraform creates
(`infra/terraform/environments/qa` and `prod`). Prices are the public on-demand list prices of
us-east-1 (USD, without taxes, free tier or savings plans). Re-check them in the
[AWS Pricing Calculator](https://calculator.aws/) before quoting: list prices change.

In the Learner Lab nothing runs 24/7: each environment is applied for a work session and destroyed
afterwards, so the real spend is a few dollars per session.

| Resource | QA | Prod | Unit price used |
|---|---|---|---|
| ECS Fargate, auth + venue | 2 tasks × 0.5 vCPU / 1 GB, **Spot**: **$133** | 4 tasks (min of 2-6) × 1 vCPU / 2 GB, on-demand: **$1,730** | $0.04048 vCPU-h, $0.004445 GB-h; Spot ≈ 70 % less |
| ECS Fargate, Kafka | 0.5 vCPU / 1 GB: **$216** | 0.5 vCPU / 1 GB: **$216** | as above |
| RDS PostgreSQL × 3 (auth, venue, automation) | `db.t3.micro` single-AZ, 20 GB: **$530** | `db.t3.small` Multi-AZ, 20 GB, 7 days of backups: **$1,953** | $0.017 / $0.068 per h; $0.115 / $0.23 per GB-month |
| EC2 (web, n8n, bastion) | t3.micro, t3.small, t3.micro: **$364** | t3.medium, t3.medium, t3.small: **$910** | $0.0104 / $0.0208 / $0.0416 per h |
| EBS (root volumes, ~36 GB) | **$35** | **$35** | $0.08 per GB-month |
| Public IPv4 (bastion, web, n8n, Kafka) | 4: **$175** | 4 (bastion as Elastic IP): **$175** | $0.005 per IP-h |
| Application Load Balancer (internal) | **$267** | **$337** | $0.0225 per h + LCUs |
| Network Load Balancer (Kafka) | **$197** | **$197** | $0.0225 per h |
| VPC interface endpoints (4 services) | 1 AZ: **$350** | 3 AZs: **$1,051** | $0.01 per endpoint, AZ and h |
| Transit Gateway (2 attachments) | **$876** | **$876** | $0.05 per attachment-h |
| API Gateway HTTP API | ~1 M requests/month: **$12** | ~10 M requests/month: **$120** | $1.00 per million |
| Secrets Manager (4 secrets) | **$19** | **$19** | $0.40 per secret-month |
| CloudWatch Logs | ~2 GB/month: **$12** | ~10 GB/month: **$60** | $0.50 per GB ingested |
| ECR, S3 state, DynamoDB lock, Lambda | **$5** | **$5** | storage and requests |
| **Total per year** | **≈ $3,190** | **≈ $7,680** | Prod ≈ **2.4 × QA** |

## Why Prod costs more

- **Availability**: at least two tasks per service spread over three AZs, Multi-AZ databases with seven days
  of backups and deletion protection, endpoints in every AZ. A failed task, instance or AZ does not stop the API.
- **Capacity**: tasks twice as big and autoscaling up to six per service, so Prod holds the load test that
  saturates QA (`tests/load/capacity-100k.js`, [SLA.md](SLA.md)).
- **No Spot**: Prod tasks run on-demand, so AWS never reclaims them in the middle of an event.

## Why QA is cheap

- One small Spot task per service (up to two), single-AZ micro databases with one day of backups, endpoints in
  a single AZ and no Elastic IP on the bastion. QA proves that the system works, not that it scales.

## Where to save next

- Transit Gateway is the largest fixed cost of QA: VPC peering between the hub and the workload VPC is free
  apart from data transfer.
- A Compute Savings Plan (1 year, no upfront) takes about 20 % off the Prod Fargate line.
- Reserved instances for the three Prod databases take about 35 % off the RDS line.
