import http from 'k6/http';
import { check } from 'k6';
import { genericPayload } from './lib/payloads.js';

export const options = {
  scenarios: {
    spike: {
      executor: 'ramping-arrival-rate',
      startRate: Number(__ENV.START_RATE || 100),
      timeUnit: '1s',
      preAllocatedVUs: Number(__ENV.PREALLOCATED_VUS || 100),
      maxVUs: Number(__ENV.MAX_VUS || 1000),
      stages: [
        { target: Number(__ENV.BASE_RATE || 200), duration: '1m' },
        { target: Number(__ENV.SPIKE_RATE || 1000), duration: '1m' },
        { target: Number(__ENV.BASE_RATE || 200), duration: '2m' },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.05'],
    http_req_duration: ['p(95)<2000', 'p(99)<5000'],
  },
};

const gatewayUrl = __ENV.GATEWAY_URL || 'http://localhost:8080';
const apiKey = __ENV.GENERIC_DEV_API_KEY || 'change-me';

export default function () {
  const eventId = `spike-${__VU}-${__ITER}-${Date.now()}`;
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
