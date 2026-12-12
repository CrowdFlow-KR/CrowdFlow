// Capacity test: TOTAL requests (100,000 by default) at a fixed arrival rate against a deployed
// environment, through its API Gateway. The same script runs against QA and Prod:
//   QA (1-2 small tasks, gateway limited to 50 req/s) is expected to saturate: 429s and high latency;
//   Prod (2-6 tasks, higher gateway limit) is expected to hold the SLA: p(95) < 3 s, errors < 1%.
// The thresholds are the SLA, so a run that does not hold it exits with a non-zero code.
//
//   docker run --rm -v "$PWD/tests/load:/scripts" -e BASE_URL=https://<api>.execute-api.us-east-1.amazonaws.com \
//     -e ADMIN_EMAIL=... -e ADMIN_PASSWORD=... -e RATE=400 grafana/k6:2.4.0 run \
//     --summary-export=/scripts/results/capacity-prod.json /scripts/capacity-100k.js
import http from 'k6/http';
import { check, fail } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8082';
const AUTH_URL = __ENV.AUTH_URL || BASE_URL;
const ADMIN_EMAIL = __ENV.ADMIN_EMAIL || 'admin@crowdflow.local';
const ADMIN_PASSWORD = __ENV.ADMIN_PASSWORD;
const TOTAL = Number(__ENV.TOTAL || 100000);
const RATE = Number(__ENV.RATE || 400); // requests per second
const DURATION_S = Math.ceil(TOTAL / RATE);

export const options = {
  scenarios: {
    capacity: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: `${DURATION_S}s`,
      preAllocatedVUs: Math.min(RATE, 500),
      maxVUs: Number(__ENV.MAX_VUS || 1500),
    },
  },
  thresholds: {
    // SLA (docs/SLA.md): p(95) under 3 s and less than 1% failed requests.
    http_req_duration: ['p(95)<3000'],
    http_req_failed: ['rate<0.01'],
    // Fewer requests than planned means the generator itself could not keep the rate.
    dropped_iterations: [`count<${Math.ceil(TOTAL * 0.01)}`],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

const auth = (token) => ({ headers: { Authorization: `Bearer ${token}` } });
const jsonAuth = (token) => ({ headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` } });

// One login and one venue with three zones, so the reads return real data.
export function setup() {
  if (!ADMIN_PASSWORD) {
    throw new Error('Set ADMIN_PASSWORD (terraform output -raw admin_password)');
  }
  const login = http.post(`${AUTH_URL}/api/auth/login`,
    JSON.stringify({ email: ADMIN_EMAIL, password: ADMIN_PASSWORD }),
    { headers: { 'Content-Type': 'application/json' } });
  check(login, { 'admin login 200': (r) => r.status === 200 }) || fail(`login failed: ${login.status}`);
  const token = login.json('accessToken');

  const venue = http.post(`${BASE_URL}/api/venues`,
    JSON.stringify({ name: `Capacity test ${Date.now()}`, address: 'k6', capacity: 10000 }), jsonAuth(token));
  check(venue, { 'venue created': (r) => r.status === 201 }) || fail(`venue not created: ${venue.status}`);
  const venueId = venue.json('id');
  for (const [name, capacity] of [['North', 4000], ['South', 4000], ['VIP', 500]]) {
    http.post(`${BASE_URL}/api/venues/${venueId}/zones`,
      JSON.stringify({ name, capacity, areaSquareMeters: capacity / 2, alertThresholdPercent: 85 }), jsonAuth(token));
  }
  console.log(`${TOTAL} requests at ${RATE}/s for ${DURATION_S}s against ${BASE_URL}`);
  return { token, venueId };
}

// One request per iteration, so iterations = requests: 4 of 5 list the venues, 1 of 5 reads the zones.
export default function ({ token, venueId }) {
  if (__ITER % 5 === 4) {
    const zones = http.get(`${BASE_URL}/api/venues/${venueId}/zones`, { ...auth(token), tags: { name: 'zones' } });
    check(zones, { 'zones 200': (r) => r.status === 200 });
  } else {
    const venues = http.get(`${BASE_URL}/api/venues`, { ...auth(token), tags: { name: 'venues' } });
    check(venues, { 'venues 200': (r) => r.status === 200 });
  }
}

export function teardown({ token, venueId }) {
  http.del(`${BASE_URL}/api/venues/${venueId}`, null, jsonAuth(token));
}
