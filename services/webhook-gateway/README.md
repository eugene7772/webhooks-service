# Webhook Gateway

Принимает HTTP webhook-запросы, проверяет источник, выполняет admission control и публикует raw events в Kafka.

Локальный порт: `8080`.

Health:

```text
GET http://localhost:8080/actuator/health
```

Configuration:

- читает source configs из Kafka topic `platform.source-config.v1`;
- хранит source configs в локальном in-memory cache;
- readiness остается `DOWN`, пока source config cache не получил конфигурацию.

Webhook endpoint:

```text
POST http://localhost:8080/api/v1/webhooks/{sourceKey}
```

Generic example:

```bash
curl -i \
  -X POST http://localhost:8080/api/v1/webhooks/generic-dev \
  -H "Content-Type: application/json" \
  -H "X-API-Key: $GENERIC_DEV_API_KEY" \
  -H "X-Correlation-ID: demo-correlation-id" \
  -d '{
    "externalEventId": "evt-123",
    "eventType": "test.created",
    "occurredAt": "2026-07-03T10:00:00Z",
    "aggregateId": "user-123",
    "payload": {
      "message": "hello"
    }
  }'
```

Telegram example:

```bash
curl -i \
  -X POST http://localhost:8080/api/v1/webhooks/telegram-prod \
  -H "Content-Type: application/json" \
  -H "X-Telegram-Bot-Api-Secret-Token: $TELEGRAM_PROD_WEBHOOK_SECRET" \
  -H "X-Correlation-ID: telegram-demo-correlation-id" \
  -d '{
    "update_id": 100001,
    "message": {
      "message_id": 10,
      "date": 1783144800,
      "chat": {
        "id": 123456789,
        "type": "private"
      },
      "text": "hello"
    }
  }'
```

On success Gateway returns `202 Accepted` after publishing:

- raw event to `raw.webhooks.v1`;
- `ACCEPTED` audit event to `audit.events.v1`.
