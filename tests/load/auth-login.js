// Load test of login. Passwords are hashed with BCrypt (cost 12), which is slow on purpose
// (about 250 ms of CPU per attempt) to resist brute force. That is why this test uses fewer
// users and a higher latency limit than venue-read.js.
//
//   docker run --rm --network host -v "$PWD/tests/load:/scripts" \
//     -e ADMIN_PASSWORD=... grafana/k6:2.4.0 run /scripts/auth-login.js
import http from 'k6/http';
import { check, sleep } from 'k6';

const AUTH_URL = __ENV.AUTH_URL || 'http://localhost:8081';
const ADMIN_EMAIL = __ENV.ADMIN_EMAIL || 'admin@crowdflow.local';
const ADMIN_PASSWORD = __ENV.ADMIN_PASSWORD;

export const options = {
  stages: [
    { duration: '10s', target: 5 },
    { duration: '30s', target: 5 },
    { duration: '5s', target: 0 },
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<2000'], // BCrypt-bound: see the comment above
    checks: ['rate>0.99'],
  },
};

export default function () {
  if (!ADMIN_PASSWORD) {
    throw new Error('Set ADMIN_PASSWORD (same value as in .env)');
  }
  const res = http.post(`${AUTH_URL}/api/auth/login`,
    JSON.stringify({ email: ADMIN_EMAIL, password: ADMIN_PASSWORD }),
    { headers: { 'Content-Type': 'application/json' } });
  check(res, {
    'login 200': (r) => r.status === 200,
    'has token': (r) => r.status === 200 && !!r.json('accessToken'),
  });
  sleep(1);
}
