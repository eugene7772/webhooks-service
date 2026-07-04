# Подключение нового источника

## 1. Основной принцип

Новый источник должен подключаться через конфигурацию, а не через изменение Gateway.

Если тип источника уже поддерживается Router, перезапуск сервисов не требуется.

## 2. Процесс подключения

Для MVP стартовые источники `generic` и Telegram создаются через Liquibase seed data в Event Audit API.

Дальнейшие источники подключаются через Audit API.

### Шаг 1. Создать источник в Event Audit API

Администратор создает `WebhookSource`.

Пример:

```json
{
  "sourceKey": "gitlab-prod",
  "displayName": "GitLab Production",
  "enabled": true,
  "sourceType": "GITLAB",
  "authType": "HMAC",
  "authHeaderName": null,
  "authPayloadJsonPath": null,
  "secretReference": "GITLAB_PROD_WEBHOOK_SECRET",
  "rateLimitPerSecond": 500,
  "maxPayloadBytes": 1048576,
  "externalIdJsonPath": "$.object_attributes.id"
}
```

Webhook URL:

```text
POST /api/v1/webhooks/gitlab-prod
```

### Шаг 2. Сохранить конфигурацию

Event Audit API сохраняет конфигурацию в PostgreSQL:

```text
audit.webhook_source
```

Event Audit API является владельцем этой таблицы. Gateway и Router не читают ее напрямую.

### Шаг 3. Опубликовать source config event

Event Audit API публикует изменение через transactional outbox в Kafka compacted topic:

```text
platform.source-config.v1
```

Ключ сообщения:

```text
sourceKey
```

Например:

```text
gitlab-prod
```

Compacted topic нужен, чтобы Gateway и Router после рестарта могли восстановить последнее актуальное состояние конфигурации.

### Шаг 4. Gateway обновляет локальный cache

Gateway читает `platform.source-config.v1` и обновляет in-memory cache.

После этого Gateway знает:

- существует ли `sourceKey`;
- включен ли источник;
- какой `authType` использовать;
- какой лимит payload применить;
- какой rate limit использовать;
- как извлекать `externalEventId`.

Gateway не обращается к PostgreSQL при обработке каждого webhook.

### Шаг 5. Создать routing rule

Администратор создает `RoutingRule`.

Пример:

```json
{
  "sourceKey": "gitlab-prod",
  "eventTypePattern": "merge_request.*",
  "targetTopic": "events.gitlab.v1",
  "partitionKeyJsonPath": "$.project.id",
  "enabled": true,
  "priority": 100
}
```

Event Audit API сохраняет правило в PostgreSQL:

```text
audit.routing_rule
```

После этого публикует изменение в Kafka compacted topic:

```text
platform.route-config.v1
```

Router читает topic и обновляет локальный cache routing rules.

### Шаг 6. Настроить webhook во внешней системе

Во внешней системе указывается URL:

```text
https://example.com/api/v1/webhooks/gitlab-prod
```

Также настраивается секрет или иной credential, соответствующий `authType`.

## 2.1. Источники с разной авторизацией

Не все webhook-провайдеры передают авторизационный токен одинаково.

Конфигурация должна поддерживать как источники с обязательным auth header, так и источники без него.

### Telegram

Telegram может отправлять секретный токен в header:

```text
X-Telegram-Bot-Api-Secret-Token
```

Конфигурация:

```json
{
  "sourceKey": "telegram-prod",
  "displayName": "Telegram Production Bot",
  "enabled": true,
  "sourceType": "TELEGRAM",
  "authType": "CUSTOM_HEADER",
  "authHeaderName": "X-Telegram-Bot-Api-Secret-Token",
  "authPayloadJsonPath": null,
  "secretReference": "TELEGRAM_PROD_WEBHOOK_SECRET",
  "rateLimitPerSecond": 300,
  "maxPayloadBytes": 1048576,
  "externalIdJsonPath": "$.update_id"
}
```

Gateway проверяет, что header присутствует и его значение совпадает с секретом из `secretReference`.

Тестовый Telegram payload:

```json
{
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
}
```

Router нормализует его в:

```json
{
  "source": "TELEGRAM",
  "sourceKey": "telegram-prod",
  "externalEventId": "100001",
  "eventType": "telegram.update",
  "aggregateId": "123456789"
}
```

После маршрутизации событие публикуется в `tg_updates-dev1`.

### VK или другой источник без auth header

Если провайдер не передает отдельный auth header, но передает секрет внутри payload, источник должен быть настроен как `PAYLOAD_SECRET`.

Для VK Callback API типовая модель такая:

- при подтверждении сервера приходит событие `confirmation`;
- сервер должен вернуть confirmation code;
- при обычных событиях может приходить поле `secret` в JSON body, если секретный ключ настроен в VK;
- отдельный auth header не используется.

Пример:

```json
{
  "sourceKey": "vk-prod",
  "displayName": "VK Production Callback",
  "enabled": true,
  "sourceType": "VK",
  "authType": "PAYLOAD_SECRET",
  "authHeaderName": null,
  "authPayloadJsonPath": "$.secret",
  "secretReference": "vk-prod-callback-secret",
  "rateLimitPerSecond": 300,
  "maxPayloadBytes": 1048576,
  "externalIdJsonPath": "$.event_id"
}
```

Если провайдер действительно не имеет никакого секрета или подписи, тогда используется `authType = NONE`.

## 2.2. Как задается целевой topic

Целевой Kafka topic задается в routing rule, а не зашивается в код.

Пример:

```json
{
  "sourceKey": "telegram-prod",
  "eventTypePattern": "telegram.update",
  "targetTopic": "tg_updates-dev1",
  "partitionKeyJsonPath": "$.message.chat.id",
  "enabled": true,
  "priority": 100
}
```

После этого:

1. Gateway принимает Telegram webhook.
2. Router нормализует событие.
3. Router публикует событие в `tg_updates-dev1`.
4. Целевой бизнес-сервис читает `tg_updates-dev1` своей consumer group.

Платформа не знает бизнес-логику целевого сервиса. Она отвечает за прием, нормализацию, маршрутизацию, retry, DLQ и аудит.

### Шаг 7. Проверить тестовым событием

Проверка:

1. Внешняя система отправляет test webhook.
2. Gateway возвращает `202 Accepted`.
3. В Kafka появляется сообщение в `raw.webhooks.v1`.
4. Router нормализует событие.
5. Router публикует событие в target topic.
6. Audit API показывает событие и попытки обработки.
7. Метрики показывают успешную обработку.

## 3. Нужно ли перезапускать сервисы

| Изменение | Нужен рестарт? | Комментарий |
|---|---:|---|
| Новый источник уже поддерживаемого типа | Нет | Достаточно config event |
| Новый routing rule | Нет | Router обновляет cache из compacted topic |
| Изменение rate limit | Нет | Gateway обновляет cache |
| Изменение max payload size | Нет | Gateway обновляет cache |
| Отключение источника | Нет | Gateway обновляет cache |
| Новый secret value | Обычно нет | Если secret provider поддерживает runtime reload |
| Новый target topic | Обычно нет | Если topic уже создан или auto-create разрешен |
| Изменение количества partitions | Нет | Но произойдет Kafka rebalance |
| Новый source type, например первый Jira normalizer | Да, нужен новый деплой Router | Требуется новый код нормализации |
| Новый auth type, например OAuth вместо HMAC/API key | Да, нужен новый деплой Gateway | Требуется новый код авторизации |
| Новая логика маршрутизации, не выражаемая rules | Да, нужен новый деплой Router | Требуется новый код |

## 4. Поведение при ошибках подключения

Если Gateway не знает `sourceKey`:

```text
404 Not Found или 403 Forbidden
```

Для MVP предпочтительнее `404`, если не требуется скрывать факт существования источников.

Если источник отключен:

```text
403 Forbidden
```

Если подпись неверная:

```text
403 Forbidden
```

Если payload слишком большой:

```text
413 Payload Too Large
```

Если Router не знает `sourceType`:

```text
DLQ
```

Если route не найден:

```text
DLQ или ROUTE_NOT_FOUND
```

Для MVP `ROUTE_NOT_FOUND` считается permanent error и отправляется в DLQ.

## 5. Почему конфигурация не читается напрямую из PostgreSQL

Gateway находится в hot path входящего трафика. Если на каждый webhook делать запрос в PostgreSQL:

- растет latency;
- PostgreSQL становится узким местом;
- сбой БД влияет на прием webhook;
- сложнее масштабировать Gateway.

Поэтому Gateway и Router используют локальный cache, который обновляется через Kafka compacted topics.

## 6. Когда требуется изменение кода

Код меняется только если новая интеграция требует новой логики:

- новый формат payload, который не поддерживается существующим normalizer;
- новый способ проверки подписи или авторизации;
- новая стратегия маршрутизации;
- новая бизнес-логика retry или error classification.

Новый экземпляр уже поддерживаемой системы должен подключаться без изменения кода и без рестарта сервисов.

## 7. Generic source для MVP

`generic` — тестовый источник для быстрой проверки end-to-end pipeline без особенностей конкретного провайдера.

Формат запроса:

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

Предлагаемый source config:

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

Предлагаемый routing rule:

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
