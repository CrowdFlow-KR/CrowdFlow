# Load tests (k6)

| Script | Load | Thresholds (the run fails if one is not met) |
|---|---|---|
| `venue-read.js` | ramp to 50 virtual users in 15 s, hold 1 min, ramp down. Each user lists venues and the zones of a venue, then waits 1 s | errors < 1%, p(95) of reads < 500 ms, checks > 99% |
| `auth-login.js` | 5 virtual users logging in for 30 s | errors < 1%, p(95) < 2 s, checks > 99% |

Login has its own limits because passwords are hashed with BCrypt (cost 12), which takes about
250 ms of CPU per attempt on purpose, to make brute force expensive.

`venue-read.js` creates its own venue with three zones in `setup()` and deletes it in `teardown()`.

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
