# Локальные соглашения MVP

## 1. Maven coordinates

```text
groupId = ru.highload
```

Artifact IDs:

```text
webhook-gateway
event-router
event-audit-api
```

## 2. Локальные порты

```text
Webhook Gateway  -> 8080
Event Router     -> 8081
Event Audit API  -> 8082
```

Router не имеет публичного бизнес REST API. Порт `8081` используется для actuator endpoints.

## 3. Локальные environment variables

Реальные секреты не хранятся в БД и не коммитятся в Git.

`secretReference` в БД хранит имя environment variable.

Минимальный набор для MVP:

```text
GENERIC_DEV_API_KEY
TELEGRAM_PROD_WEBHOOK_SECRET
```

Для репозитория можно добавить `.env.example` без реальных значений.

Пример `.env.example`:

```text
GENERIC_DEV_API_KEY=change-me
TELEGRAM_PROD_WEBHOOK_SECRET=change-me
KAFKA_TRANSACTION_ID_PREFIX=event-router-local-tx-
```

## 4. Seed начальных конфигураций

Начальные source/routing configs для `generic` и Telegram создаются через Liquibase seed data в Event Audit API.

Причина:

- локальный запуск не требует ручного заполнения БД;
- конфигурация версионируется вместе с миграциями;
- Gateway и Router получают конфигурацию стандартным способом через Kafka compacted topics.

## 5. Generic webhook format

`generic` — тестовый источник для проверки end-to-end pipeline.

Формат payload:

```json
{
  "externalEventId": "evt-123",
  "eventType": "test.created",
  "occurredAt": "2026-07-03T10:00:00Z",
  "aggregateId": "user-123",
  "payload": {
    "message": "hello"
  }
}
```

`GenericNormalizer` переносит поля в единую модель события:

- `externalEventId` -> `externalEventId`;
- `eventType` -> `eventType`;
- `occurredAt` -> `occurredAt`;
- `aggregateId` -> partition key candidate;
- `payload` -> normalized payload.

## 6. Generic source config

```json
{
  "sourceKey": "generic-dev",
  "displayName": "Generic Dev Source",
  "enabled": true,
  "sourceType": "GENERIC",
  "authType": "API_KEY",
  "authHeaderName": "X-API-Key",
  "authPayloadJsonPath": null,
  "secretReference": "GENERIC_DEV_API_KEY",
  "rateLimitPerSecond": 100,
  "maxPayloadBytes": 1048576,
  "externalIdJsonPath": "$.externalEventId"
}
```

## 7. Generic routing rule

```json
{
  "sourceKey": "generic-dev",
  "eventTypePattern": "test.*",
  "targetTopic": "generic_events-dev1",
  "partitionKeyJsonPath": "$.aggregateId",
  "enabled": true,
  "priority": 100
}
```
