import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 2,
  duration: '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1000'],
  },
};

const gatewayUrl = __ENV.GATEWAY_URL || 'http://localhost:8080';
const sourceKey = __ENV.SOURCE_KEY || 'generic-dev';

export default function () {
  const eventId = `k6-${__VU}-${__ITER}-${Date.now()}`;
  const payload = JSON.stringify({
    externalEventId: eventId,
    eventType: 'test.created',
    occurredAt: new Date().toISOString(),
    aggregateId: `user-${__VU}`,
    payload: {
      message: 'hello from k6',
    },
  });

  const response = http.post(`${gatewayUrl}/api/v1/webhooks/${sourceKey}`, payload, {
    headers: {
      'Content-Type': 'application/json',
      'X-Correlation-ID': eventId,
    },
  });

  check(response, {
    'Gateway returns 202': (r) => r.status === 202,
    'Correlation header returned': (r) => Boolean(r.headers['X-Correlation-ID']),
  });

  sleep(1);
}
