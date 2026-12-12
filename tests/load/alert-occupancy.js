// Load test of the alert path: 30 head-count sensors reporting every second, and operators reading
// the active alerts. Each report makes alert ask venue for the zone (circuit breaker + retry), keep one
// alert per zone in DynamoDB and, when one opens, start the notification saga on Kafka.
// The run fails (non-zero exit code) if a threshold is not met, which fails the CI job.
//
//   docker run --rm --network host -v "$PWD/tests/load:/scripts" \
//     -e ADMIN_PASSWORD=... grafana/k6:2.4.0 run /scripts/alert-occupancy.js
import http from 'k6/http';
import { check, fail, group, sleep } from 'k6';

const AUTH_URL = __ENV.AUTH_URL || 'http://localhost:8081';
const VENUE_URL = __ENV.VENUE_URL || 'http://localhost:8082';
const ALERT_URL = __ENV.ALERT_URL || 'http://localhost:8084';
const ADMIN_EMAIL = __ENV.ADMIN_EMAIL || 'admin@crowdflow.local';
const ADMIN_PASSWORD = __ENV.ADMIN_PASSWORD;

export const options = {
  stages: [
    { duration: '15s', target: 30 }, // ramp up
    { duration: '1m', target: 30 }, // hold
    { duration: '10s', target: 0 }, // ramp down
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'], // 204 (no alert) counts as success
    'http_req_duration{group:::head counts}': ['p(95)<800'],
    'http_req_duration{group:::alert reads}': ['p(95)<500'],
    checks: ['rate>0.99'],
  },
};

const json = (token) => ({
  headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
});

// Runs once: log in and create a venue with four zones of 1000 people (alert at 800).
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
    JSON.stringify({ name: `Alert load ${Date.now()}`, address: 'k6', capacity: 4000 }), json(token));
  const venueId = venue.json('id');
  const zoneIds = [];
  for (const name of ['Gate A', 'Gate B', 'Field', 'Stand']) {
    const zone = http.post(`${VENUE_URL}/api/venues/${venueId}/zones`,
      JSON.stringify({ name, capacity: 1000, areaSquareMeters: 500, alertThresholdPercent: 80 }), json(token));
    zoneIds.push(zone.json('id'));
  }
  return { token, venueId, zoneIds };
}

export default function ({ token, venueId, zoneIds }) {
  const zoneId = zoneIds[(__VU + __ITER) % zoneIds.length];
  // Mostly normal crowds; about one report in ten goes over the threshold and opens or raises an alert.
  const occupancy = Math.random() < 0.9 ? Math.floor(Math.random() * 790) : 800 + Math.floor(Math.random() * 250);

  group('head counts', () => {
    const report = http.post(`${ALERT_URL}/api/alerts/occupancy`,
      JSON.stringify({ venueId, zoneId, occupancy }), json(token));
    check(report, {
      'under the threshold: 204': (r) => occupancy >= 800 || r.status === 204,
      'over the threshold: 201 with the alert': (r) => occupancy < 800 || (r.status === 201 && r.json('zoneId') === zoneId),
    });
  });

  if (__ITER % 5 === 0) {
    group('alert reads', () => {
      const active = http.get(`${ALERT_URL}/api/alerts?venueId=${venueId}`, json(token));
      check(active, {
        'list alerts 200': (r) => r.status === 200,
        'at most one active alert per zone': (r) => r.status === 200 && r.json().length <= zoneIds.length,
      });
    });
  }

  sleep(1); // a sensor reports about once a second
}

// Runs once at the end: resolve the alerts and remove the venue.
export function teardown({ token, venueId }) {
  const active = http.get(`${ALERT_URL}/api/alerts?venueId=${venueId}`, json(token));
  for (const alert of active.status === 200 ? active.json() : []) {
    http.post(`${ALERT_URL}/api/alerts/${alert.id}/resolve`, null, json(token));
  }
  http.del(`${VENUE_URL}/api/venues/${venueId}`, null, json(token));
}
