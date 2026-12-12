# Service levels

What CrowdFlow promises in Prod, and how each promise is measured. QA has no SLA: it is sized to show
where the system saturates.

| Indicator | Objective (Prod) | Measured by |
|---|---|---|
| Latency through the API Gateway | p(95) **< 3 s**, p(99) < 5 s | k6 `tests/load/capacity-100k.js` (threshold `p(95)<3000`), API Gateway access log `latencyMs` |
| Errors | **< 1 %** of requests fail (5xx, timeouts, 429) | k6 threshold `http_req_failed rate<0.01`, ALB `HTTPCode_Target_5XX_Count` |
| Availability of auth and venue | **99.5 %** per month (≈ 3.6 h of downtime) | n8n WF4: a health check per service every minute, `GET /webhook/service-health` shows the failures of the last hour |
| Capacity | **100,000 requests** at 400 req/s within the latency and error objectives | `load.yml` against Prod, summary JSON kept as an artifact |
| Recovery of a failed deployment | automatic rollback | ECS deployment circuit breaker (rollback on), Newman after every deployment |
| Data loss | at most 5 minutes | RDS Multi-AZ (synchronous standby) and point-in-time restore, 7 days of backups |

## Between services

- venue validates tokens with auth's public key, cached from the JWKS: no call to auth per request.
- Events (`venue.changed`, `user.created`) are asynchronous; n8n processes them within seconds. The Postman
  collection waits up to 20-30 s for them, so a slower pipeline fails the black-box tests.
- Every HTTP client has a timeout: n8n's health checks 3 s, API Gateway 29 s to the ALB.

## How QA and Prod compare under the same load

The same 100,000-request test runs against both (`load.yml`):

| | QA | Prod |
|---|---|---|
| Gateway limit | 50 req/s, burst 100 | 1,000 req/s, burst 2,000 |
| Tasks per service | 1-2 × 0.5 vCPU | 2-6 × 1 vCPU |
| Expected result | saturates: 429s from the gateway and p(95) above the objective | holds: p(95) < 3 s, errors < 1 % |

The result of each run is in the workflow summary and in the `capacity-<env>.json` artifact.
