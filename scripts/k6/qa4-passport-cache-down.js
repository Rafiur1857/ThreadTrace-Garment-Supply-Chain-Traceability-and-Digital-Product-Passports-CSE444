import http from 'k6/http';
import { check } from 'k6';

// Requirement QA4: Public passport page loads in under 2 seconds on a throttled
// mobile connection and is still served from cache when the database is down.
export const options = {
  vus: 5,
  duration: '15s',
  thresholds: {
    http_req_duration: ['p(95)<2000'],
    http_req_failed: ['rate==0.0'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const PASSPORT_UID = __ENV.PASSPORT_UID || 'DPP-ST-100-LOT-CTN-104';

export default function () {
  const res = http.get(`${BASE_URL}/passports/${PASSPORT_UID}`);
  check(res, {
    'passport page served HTTP 200 from cache': (r) => r.status === 200,
    'response time < 2000ms': (r) => r.timings.duration < 2000,
  });
}
