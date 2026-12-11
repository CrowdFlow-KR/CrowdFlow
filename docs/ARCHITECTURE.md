# Architecture

CrowdFlow monitors crowd density in venues. This page is the high-level view; the decisions behind it are in
[decisions.md](decisions.md) (ADR-1..13) and the infrastructure details in
[infra/terraform/README.md](../infra/terraform/README.md).

## One environment in AWS (QA and Prod have the same shape, Prod is bigger)

```mermaid
flowchart LR
    subgraph clients[Clients]
        web[Web app]
        desktop[Desktop .exe / .dmg]
        mobile[Android APK]
    end

    subgraph aws[AWS account: one per environment]
        apigw[API Gateway<br/>HTTP API, throttling, access log]
        lambda[Lambda<br/>/lambda/status]

        subgraph vpc[Workload VPC]
            subgraph private[Private subnets]
                alb[Internal ALB<br/>path rules + monitoring listeners]
                auth[auth<br/>ECS Fargate, autoscaling]
                venue[venue<br/>ECS Fargate, autoscaling]
                authdb[(RDS PostgreSQL<br/>auth)]
                venuedb[(RDS PostgreSQL<br/>venue)]
                autodb[(RDS PostgreSQL<br/>automation)]
                nlb[Internal NLB]
                endpoints[VPC endpoints<br/>ECR, Logs, Secrets Manager, S3]
            end
            subgraph public[Public subnets]
                webec2[EC2 + Nginx<br/>web app]
                kafka[Kafka<br/>ECS Fargate]
                n8n[n8n<br/>Elastic Beanstalk]
            end
        end

        subgraph hub[Hub VPC]
            bastion[Bastion<br/>Elastic IP in Prod]
        end

        secrets[Secrets Manager]
        ecr[ECR]
        state[(S3 state + DynamoDB lock)]
    end

    web & desktop & mobile -->|HTTPS + JWT| apigw
    apigw -->|VPC link| alb
    apigw --> lambda
    alb -->|/api/auth/*, /.well-known/*| auth
    alb -->|/api/venues*| venue
    alb -->|everything else| webec2
    auth --> authdb
    venue --> venuedb
    venue -->|JWKS of auth, cached| alb
    venue -->|venue.changed, outbox| nlb
    auth -->|user.created| nlb
    nlb --> kafka
    kafka -->|WF2 audit, WF3 onboarding| n8n
    n8n -->|WF4 GET /actuator/health, every minute| alb
    n8n --> autodb
    auth & venue -.->|images, logs, secrets| endpoints
    endpoints -.-> ecr & secrets
    bastion -->|SSH, Transit Gateway| webec2
    bastion -->|SSH tunnel| authdb
```

## Delivery pipeline

```mermaid
flowchart LR
    feature[feature/CF-XX] -->|PR: ci.yml + qa-tests.yml| dev
    dev -->|PR| qa
    qa -->|push: deploy.yml| qaenv[QA account<br/>images qa-&lt;sha&gt;, terraform apply, Newman]
    qa -->|PR slices, at most 100 files| main
    main -->|push: deploy.yml| approval{production<br/>approval}
    approval --> prodenv[Prod account<br/>images prod-vX.Y.Z, terraform apply, Newman]
    prodenv --> release[release.yml<br/>tag vX.Y.Z + GitHub release]
```

## Services and their data

| Service | Owns | Database | Talks to others through |
|---|---|---|---|
| auth | users, roles, refresh tokens, the RS256 signing key | RDS PostgreSQL `auth` | JWKS (public key), `user.created` on Kafka |
| venue | venues, zones, exits, connections | RDS PostgreSQL `venue` | `venue.changed` on Kafka (transactional outbox) |
| n8n | audit log, onboarding log, health log | RDS PostgreSQL `automation` | consumes Kafka, calls the monitoring listeners |

No service reads another service's database (ADR-5).
