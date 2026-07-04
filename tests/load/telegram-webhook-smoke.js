import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 1,
  duration: '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1000'],
  },
};

const gatewayUrl = __ENV.GATEWAY_URL || 'http://localhost:8080';
const sourceKey = __ENV.SOURCE_KEY || 'telegram-prod';
const telegramSecret = __ENV.TELEGRAM_PROD_WEBHOOK_SECRET || 'dev-telegram-secret';

export default function () {
  const updateId = Number(`${Date.now()}${__ITER}`.slice(0, 12));
  const payload = JSON.stringify({
    update_id: updateId,
    message: {
      message_id: __ITER + 1,
      date: Math.floor(Date.now() / 1000),
      chat: {
        id: 123456789,
        type: 'private',
      },
      text: 'hello from k6 telegram smoke',
    },
  });

  const response = http.post(`${gatewayUrl}/api/v1/webhooks/${sourceKey}`, payload, {
    headers: {
      'Content-Type': 'application/json',
      'X-Telegram-Bot-Api-Secret-Token': telegramSecret,
      'X-Correlation-ID': `telegram-${updateId}`,
    },
  });

  check(response, {
    'Gateway returns 202': (r) => r.status === 202,
    'Correlation header returned': (r) => Boolean(r.headers['X-Correlation-ID']),
  });

  sleep(1);
}
