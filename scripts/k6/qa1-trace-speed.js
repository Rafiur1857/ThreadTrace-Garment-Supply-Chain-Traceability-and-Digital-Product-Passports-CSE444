import http from 'k6/http';
import { check } from 'k6';

// Requirement QA1: A backward or forward trace across 6 process levels
// returns within 2 seconds (2000 ms) on a dataset of 200,000 lots and 2,000,000 events.
export const options = {
  vus: 10,
  duration: '20s',
  thresholds: {
    http_req_duration: ['p(95)<2000', 'max<2000'],
    http_req_failed: ['rate==0.0'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const TARGET_CARTON_LOT_ID = __ENV.CARTON_LOT_ID;
const SOURCE_FABRIC_LOT_ID = __ENV.FABRIC_LOT_ID;

export default function () {
  const bwdRes = http.get(`${BASE_URL}/api/v1/trace/backward/${TARGET_CARTON_LOT_ID}`);
  check(bwdRes, {
    'backward trace HTTP 200': (r) => r.status === 200,
    'backward trace depth >= 5': (r) => r.json('maxDepthReached') >= 5,
    'backward trace under 2000ms': (r) => r.timings.duration < 2000,
  });

  const fwdRes = http.get(`${BASE_URL}/api/v1/trace/forward/${SOURCE_FABRIC_LOT_ID}`);
  check(fwdRes, {
    'forward trace HTTP 200': (r) => r.status === 200,
    'forward trace depth >= 5': (r) => r.json('maxDepthReached') >= 5,
    'forward trace under 2000ms': (r) => r.timings.duration < 2000,
  });
}
