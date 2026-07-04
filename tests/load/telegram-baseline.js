import http from 'k6/http';
import { check } from 'k6';
import { telegramPayload } from './lib/payloads.js';

export const options = {
  scenarios: {
    baseline: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.RATE || 50),
      timeUnit: '1s',
      duration: __ENV.DURATION || '5m',
      preAllocatedVUs: Number(__ENV.PREALLOCATED_VUS || 30),
      maxVUs: Number(__ENV.MAX_VUS || 100),
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1000', 'p(99)<2000'],
  },
};

const gatewayUrl = __ENV.GATEWAY_URL || 'http://localhost:8080';
const telegramSecret = __ENV.TELEGRAM_PROD_WEBHOOK_SECRET || 'change-me';

export default function () {
  const updateId = Number(`${Date.now()}${__ITER}`.slice(0, 12));
  const response = http.post(`${gatewayUrl}/api/v1/webhooks/telegram-prod`, telegramPayload(updateId), {
    headers: {
      'Content-Type': 'application/json',
      'X-Telegram-Bot-Api-Secret-Token': telegramSecret,
      'X-Correlation-ID': `telegram-${updateId}`,
    },
  });

  check(response, {
    'Gateway returns 202': (r) => r.status === 202,
  });
}
