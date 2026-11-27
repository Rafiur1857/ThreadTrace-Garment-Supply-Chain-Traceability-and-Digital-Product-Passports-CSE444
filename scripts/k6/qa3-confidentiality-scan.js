import http from 'k6/http';
import { check } from 'k6';

// Requirement QA3: Automated scan of every public endpoint and passport page
// finds zero confidential fields, and cross-brand access attempts are all refused (HTTP 403).
export const options = {
  vus: 1,
  iterations: 1,
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const PASSPORT_UID = __ENV.PASSPORT_UID || 'DPP-ST-100-LOT-CTN-104';

export default function () {
  const pubJson = http.get(`${BASE_URL}/api/v1/passports/public/${PASSPORT_UID}`);
  check(pubJson, {
    'public JSON returns 200': (r) => r.status === 200,
    'zero confidentialAuditorDetails in public JSON': (r) =>
      r.json('confidentialAuditorDetails').length === 0,
    'no exactAddress or unitPriceUsd in public JSON body': (r) =>
      !r.body.includes('Plot 14') && !r.body.includes('4.85'),
  });

  const pubHtml = http.get(`${BASE_URL}/passports/${PASSPORT_UID}`);
  check(pubHtml, {
    'public HTML returns 200': (r) => r.status === 200,
    'no confidential address or worker count in HTML': (r) =>
      !r.body.includes('Plot 14') && !r.body.includes('1850'),
  });

  // Cross-brand access attempt: ALPINE-BRAND trying to read NORDIC-BRAND passport
  const crossBrandRes = http.get(`${BASE_URL}/api/v1/passports/${PASSPORT_UID}`, {
    headers: {
      'X-Audience-Role': 'BRAND',
      'X-Brand-Tenant': 'ALPINE-BRAND',
    },
  });
  check(crossBrandRes, {
    'cross-brand access refused with HTTP 403': (r) => r.status === 403,
  });
}
