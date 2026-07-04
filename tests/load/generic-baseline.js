import http from 'k6/http';
import { check } from 'k6';
import { genericPayload } from './lib/payloads.js';

export const options = {
  scenarios: {
    baseline: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.RATE || 100),
      timeUnit: '1s',
      duration: __ENV.DURATION || '5m',
      preAllocatedVUs: Number(__ENV.PREALLOCATED_VUS || 50),
      maxVUs: Number(__ENV.MAX_VUS || 200),
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1000', 'p(99)<2000'],
  },
};

const gatewayUrl = __ENV.GATEWAY_URL || 'http://localhost:8080';
const apiKey = __ENV.GENERIC_DEV_API_KEY || 'change-me';

export default function () {
  const eventId = `baseline-${__VU}-${__ITER}-${Date.now()}`;
  const response = http.post(`${gatewayUrl}/api/v1/webhooks/generic-dev`, genericPayload(eventId, `user-${__VU}`), {
    headers: {
      'Content-Type': 'application/json',
      'X-API-Key': apiKey,
      'X-Correlation-ID': eventId,
    },
  });

  check(response, {
    'Gateway returns 202': (r) => r.status === 202,
  });
}
