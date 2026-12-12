# Load tests (k6)

| Script | Load | Thresholds (the run fails if one is not met) |
|---|---|---|
| `venue-read.js` | ramp to 50 virtual users in 15 s, hold 1 min, ramp down. Each user lists venues and the zones of a venue, then waits 1 s | errors < 1%, p(95) of reads < 500 ms, checks > 99% |
| `alert-occupancy.js` | ramp to 30 head-count sensors in 15 s, hold 1 min, ramp down. Each reports a zone every second (1 in 10 over the alert threshold); every 5th iteration reads the active alerts | errors < 1%, p(95) of head counts < 800 ms, p(95) of alert reads < 500 ms, checks > 99% |
| `auth-login.js` | 5 virtual users logging in for 30 s | errors < 1%, p(95) < 2 s, checks > 99% |
| `capacity-100k.js` | `TOTAL` requests (100,000) at a fixed `RATE` (400/s), one request per iteration: 4 of 5 list venues, 1 of 5 reads zones | the SLA: p(95) < 3 s, errors < 1%, less than 1% of the requests dropped by the generator |

Login has its own limits because passwords are hashed with BCrypt (cost 12), which takes about
250 ms of CPU per attempt on purpose, to make brute force expensive.

`venue-read.js` creates its own venue with three zones in `setup()` and deletes it in `teardown()`.
`alert-occupancy.js` does the same with four zones, and resolves its alerts in `teardown()`. A head count
crosses three services: alert asks venue for the zone, stores the alert in DynamoDB and, when one opens,
publishes `alert.created` for the notification saga.

## Capacity test against QA and Prod (100,000 requests)

`capacity-100k.js` runs against a deployed environment through its API Gateway, from the **Load test**
workflow (`.github/workflows/load.yml`, manual: environment, requests, rate). It reads the endpoint and the
admin password from the Terraform outputs, keeps the k6 summary as the `capacity-<env>` artifact and writes
a table in the run summary.

| | QA | Prod |
|---|---|---|
| Gateway limit | 50 req/s, burst 100 | 1,000 req/s, burst 2,000 |
| Tasks per service | 1-2 × 0.5 vCPU | 2-6 × 1 vCPU |
| Expected | saturates: 429s and high latency, SLA broken (the job stays green) | holds the SLA (a broken SLA fails the job) |

From a laptop (Git Bash), with the values of `./tf.sh <account> output`:

```bash
docker run --rm -v "$PWD/tests/load:/scripts" -e BASE_URL=<api_endpoint> -e ADMIN_EMAIL=<admin_email> \
  -e ADMIN_PASSWORD=<admin_password> -e TOTAL=100000 -e RATE=400 grafana/k6:2.4.0 run \
  --summary-export=/scripts/results/capacity-qa.json /scripts/capacity-100k.js
```

Against docker compose (a quick check of the script): `-e BASE_URL=http://host.docker.internal:8082
-e AUTH_URL=http://host.docker.internal:8081 -e TOTAL=3000 -e RATE=100`. Reference run on 2026-12-10:
3,007 requests, 0% errors, p(95) 18 ms.

## Run

With the stack up (`docker compose up -d --build --wait`):

```bash
docker run --rm -v "$PWD/tests/load:/scripts" -e ADMIN_PASSWORD="$ADMIN_PASSWORD" \
  -e AUTH_URL=http://host.docker.internal:8081 -e VENUE_URL=http://host.docker.internal:8082 \
  grafana/k6:2.4.0 run --summary-export=/scripts/results/venue-read.json /scripts/venue-read.js
```

On Linux (GitHub Actions) use `--network host` and the default `localhost` URLs.
`results/` is git-ignored; CI uploads it as an artifact.

## Reference run (local, 2026-11-30)

| Script | Requests | Errors | p(95) |
|---|---|---|---|
| venue-read | 7,224 | 0% | 9.5 ms |
| auth-login | 155 | 0% | 288 ms |
