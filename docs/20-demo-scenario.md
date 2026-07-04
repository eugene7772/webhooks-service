# Demo scenario

Документ описывает последовательность демонстрации проекта: запуск инфраструктуры, отправка webhook, проверка Kafka/Audit API, replay и observability.

## 1. Запустить инфраструктуру

Из корня репозитория:

```bash
docker compose --env-file .env.example -f deploy/compose/docker-compose.yml up -d
```

Проверить UI:

- Kafka UI: `http://localhost:8085`;
- Prometheus: `http://localhost:9090`;
- Grafana: `http://localhost:3000`, `admin/admin`.

## 2. Задать секреты локально

Для PowerShell:

```powershell
$env:GENERIC_DEV_API_KEY='change-me'
$env:TELEGRAM_PROD_WEBHOOK_SECRET='change-me'
$env:KAFKA_TRANSACTION_ID_PREFIX='event-router-local-tx-'
```

Для bash:

```bash
export GENERIC_DEV_API_KEY=change-me
export TELEGRAM_PROD_WEBHOOK_SECRET=change-me
export KAFKA_TRANSACTION_ID_PREFIX=event-router-local-tx-
```

## 3. Запустить сервисы

В отдельных терминалах или из IntelliJ IDEA:

```bash
cd services/event-audit-api
mvn spring-boot:run
```

```bash
cd services/webhook-gateway
mvn spring-boot:run
```

```bash
cd services/event-router
mvn spring-boot:run
```

Проверить health:

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8081/actuator/health
curl http://localhost:8082/actuator/health
```

Gateway и Router readiness станут `UP` после получения конфигурации из compacted Kafka topics.

## 4. Проверить конфигурацию

```bash
curl http://localhost:8082/api/v1/sources
curl http://localhost:8082/api/v1/routes
```

Ожидаемые источники:

- `generic-dev`;
- `telegram-prod`.

Ожидаемые target topics:

- `generic_events-dev1`;
- `tg_updates-dev1`.

## 5. Отправить generic webhook

```bash
curl -i \
  -X POST http://localhost:8080/api/v1/webhooks/generic-dev \
  -H "Content-Type: application/json" \
  -H "X-API-Key: change-me" \
  -H "X-Correlation-ID: demo-generic-1" \
  -d '{
    "externalEventId": "demo-generic-1",
    "eventType": "test.created",
    "occurredAt": "2026-07-04T09:00:00Z",
    "aggregateId": "user-123",
    "payload": {
      "message": "hello"
    }
  }'
```

Ожидаемый ответ:

```text
HTTP/1.1 202
```

Проверить в Kafka UI:

- `raw.webhooks.v1`;
- `generic_events-dev1`;
- `audit.events.v1`.

Проверить Audit API:

```bash
curl "http://localhost:8082/api/v1/events?externalEventId=demo-generic-1"
```

Ожидаемый финальный статус после Router:

```text
ROUTED
```

## 6. Отправить Telegram webhook

```bash
curl -i \
  -X POST http://localhost:8080/api/v1/webhooks/telegram-prod \
  -H "Content-Type: application/json" \
  -H "X-Telegram-Bot-Api-Secret-Token: change-me" \
  -H "X-Correlation-ID: demo-telegram-1" \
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

Проверить topic:

```text
tg_updates-dev1
```

Проверить Audit API:

```bash
curl "http://localhost:8082/api/v1/events?source=telegram-prod&externalEventId=100001"
```

## 7. Проверить duplicate storm

```bash
k6 run -e GENERIC_DEV_API_KEY=change-me tests/load/generic-duplicate-storm.js
```

Смотреть метрики:

- `webhook_duplicates_total`;
- `webhook_accepted_total`;
- `router_events_routed_total`.

## 8. Проверить replay

Найти событие в Audit API:

```bash
curl "http://localhost:8082/api/v1/events?externalEventId=demo-generic-1"
```

Взять `id` события и вызвать:

```bash
curl -X POST http://localhost:8082/api/v1/events/{eventId}/replay
```

Проверить:

- topic `replay.commands.v1`;
- повторную публикацию в `raw.webhooks.v1`;
- audit statuses `REPLAY_REQUESTED` и `REPLAYED`.

## 9. Проверить Grafana

Открыть:

```text
http://localhost:3000
```

Dashboard:

```text
Webhooks Service Overview
```

Смотреть:

- Gateway RPS;
- Gateway latency;
- Router routed EPS;
- retry/DLQ;
- Audit saved events.

## 10. Запустить baseline нагрузку

Generic:

```bash
k6 run -e GENERIC_DEV_API_KEY=change-me -e RATE=100 -e DURATION=5m tests/load/generic-baseline.js
```

Telegram:

```bash
k6 run -e TELEGRAM_PROD_WEBHOOK_SECRET=change-me -e RATE=50 -e DURATION=5m tests/load/telegram-baseline.js
```

Spike:

```bash
k6 run -e GENERIC_DEV_API_KEY=change-me -e BASE_RATE=200 -e SPIKE_RATE=1000 tests/load/generic-spike.js
```

Основной критерий надежности:

```text
unique HTTP 202 events
=
unique target topic events
+
unique DLQ events
```
