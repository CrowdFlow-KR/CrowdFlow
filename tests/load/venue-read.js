// Load test of the venue read path: 50 concurrent users listing venues and zones.
// The run fails (non-zero exit code) if a threshold is not met, which fails the CI job.
//
//   docker run --rm --network host -v "$PWD/tests/load:/scripts" \
//     -e ADMIN_PASSWORD=... grafana/k6:2.4.0 run /scripts/venue-read.js
import http from 'k6/http';
import { check, fail, group, sleep } from 'k6';

const AUTH_URL = __ENV.AUTH_URL || 'http://localhost:8081';
const VENUE_URL = __ENV.VENUE_URL || 'http://localhost:8082';
const ADMIN_EMAIL = __ENV.ADMIN_EMAIL || 'admin@crowdflow.local';
const ADMIN_PASSWORD = __ENV.ADMIN_PASSWORD;

export const options = {
  stages: [
    { duration: '15s', target: 50 }, // ramp up
    { duration: '1m', target: 50 }, // hold
    { duration: '10s', target: 0 }, // ramp down
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'], // less than 1% errors
    'http_req_duration{group:::reads}': ['p(95)<500'], // 95% of reads under 500 ms
    checks: ['rate>0.99'],
  },
};

const json = (token) => ({
  headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
});

// Runs once: log in and create a venue with zones, so the reads return real data.
export function setup() {
  if (!ADMIN_PASSWORD) {
    throw new Error('Set ADMIN_PASSWORD (same value as in .env)');
  }
  const login = http.post(`${AUTH_URL}/api/auth/login`,
    JSON.stringify({ email: ADMIN_EMAIL, password: ADMIN_PASSWORD }),
    { headers: { 'Content-Type': 'application/json' } });
  check(login, { 'admin login 200': (r) => r.status === 200 }) || fail(`login failed: ${login.status}`);
  const token = login.json('accessToken');

  const venue = http.post(`${VENUE_URL}/api/venues`,
    JSON.stringify({ name: `Load test ${Date.now()}`, address: 'k6', capacity: 10000 }), json(token));
  const venueId = venue.json('id');
  for (const [name, capacity] of [['North', 4000], ['South', 4000], ['VIP', 500]]) {
    http.post(`${VENUE_URL}/api/venues/${venueId}/zones`,
      JSON.stringify({ name, capacity, areaSquareMeters: capacity / 2, alertThresholdPercent: 85 }), json(token));
  }
  return { token, venueId };
}

export default function ({ token, venueId }) {
  const params = { headers: { Authorization: `Bearer ${token}` } };

  group('reads', () => {
    const venues = http.get(`${VENUE_URL}/api/venues`, params);
    check(venues, { 'list venues 200': (r) => r.status === 200 });

    const zones = http.get(`${VENUE_URL}/api/venues/${venueId}/zones`, params);
    check(zones, {
      'list zones 200': (r) => r.status === 200,
      'three zones': (r) => r.status === 200 && r.json().length === 3,
    });
  });

  sleep(1); // think time of a dashboard user
}

// Runs once at the end: remove the test data.
export function teardown({ token, venueId }) {
  http.del(`${VENUE_URL}/api/venues/${venueId}`, null, json(token));
}
