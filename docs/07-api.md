# API-контракты

## 1. Webhook Gateway

```http
POST /api/v1/webhooks/{sourceKey}
X-API-Key: ...
X-Webhook-Signature: ...
X-Webhook-Timestamp: ...
X-Telegram-Bot-Api-Secret-Token: ...
X-Correlation-ID: ...
Content-Type: application/json
```

Набор обязательных auth headers зависит от конфигурации `WebhookSource.authType`.

Примеры:

- `NONE` — auth header не требуется;
- `API_KEY` — требуется API key header;
- `CUSTOM_HEADER` — требуется header из `authHeaderName`, например Telegram `X-Telegram-Bot-Api-Secret-Token`;
- `PAYLOAD_SECRET` — auth header не требуется, секрет проверяется внутри JSON payload;
- `HMAC` — требуются signature/timestamp headers;
- `JWT` — требуется bearer token.

Успешный ответ:

```http
HTTP/1.1 202 Accepted
```

```json
{
  "eventId": "01900000-0000-7000-8000-000000000001",
  "correlationId": "01900000-0000-7000-8000-000000000002",
  "status": "ACCEPTED"
}
```

HTTP-статусы:

- `202` — событие принято или уже было принято;
- `400` — некорректный payload;
- `401` — credentials отсутствуют;
- `403` — подпись или credentials неверны;
- `413` — превышен допустимый размер запроса;
- `429` — превышен rate limit;
- `503` — Kafka или другая обязательная инфраструктура недоступна.

Для дубликата возвращается `202`, поскольку webhook-провайдеры обычно повторяют доставку при других статусах.

## 2. Event Audit API

```text
GET    /api/v1/events
GET    /api/v1/events/{eventId}
GET    /api/v1/events/{eventId}/attempts
GET    /api/v1/dlq
POST   /api/v1/events/{eventId}/replay

GET    /api/v1/sources
POST   /api/v1/sources
GET    /api/v1/sources/{id}
PUT    /api/v1/sources/{id}
DELETE /api/v1/sources/{id}

GET    /api/v1/routes
POST   /api/v1/routes
PUT    /api/v1/routes/{id}
DELETE /api/v1/routes/{id}
```

Пример поиска:

```http
GET /api/v1/events?source=gitlab&status=DLQ&from=2026-06-01T00:00:00Z&to=2026-06-30T00:00:00Z&page=0&size=50
```

Replay должен принимать idempotency key:

```http
POST /api/v1/events/{eventId}/replay
Idempotency-Key: replay-request-123
```

Ответ:

```http
HTTP/1.1 200 OK
Content-Type: application/json
```

```json
{
  "eventId": "01900000-0000-7000-8000-000000000001",
  "replayCommandId": "01900000-0000-7000-8000-000000000099",
  "status": "REPLAY_REQUESTED",
  "requestedAt": "2026-07-04T09:00:00Z"
}
```

MVP-ограничение: `Idempotency-Key` для replay пока описан как будущая доработка. Текущая реализация публикует replay command сразу.
