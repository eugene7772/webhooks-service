# Открытые вопросы перед реализацией

Перед генерацией кода стоит уточнить несколько решений. Они влияют на структуру конфигурации, миграции, Kafka topics и тесты.

## 1. Имена сервисов и Java packages

Решение:

```text
Webhook Gateway  -> ru.highload.gateway
Event Router     -> ru.highload.router
Event Audit API  -> ru.highload.audit
```

Повторяющийся сегмент `webhooks` не используется.

## 2. Версия Spring Boot

Решение: Spring Boot `3.5.7`, одинаковая версия во всех `pom.xml`.

## 3. Запуск микросервисов локально

Решение: инфраструктура запускается в Docker Compose, сервисы запускаются из IDE или Maven.

## 4. PostgreSQL schemas

Решение:

```text
gateway
router
audit
```

Префикс `event_` не используется, потому что он дублирует предметную область.

## 5. Где хранить конфигурацию источников в MVP

Решение: хранить конфигурацию источников и правила маршрутизации сразу в PostgreSQL, в схеме `audit`.

Gateway и Router не читают конфигурацию напрямую из PostgreSQL. Audit API публикует изменения через transactional outbox в Kafka compacted topics:

- `platform.source-config.v1`;
- `platform.route-config.v1`.

Gateway и Router читают эти topics и держат локальный in-memory cache.

## 6. Первый поддерживаемый источник

Решение: начать с `generic` и Telegram.

`generic` — тестовый универсальный источник для проверки end-to-end pipeline.

Telegram — первый реальный источник, демонстрирующий `CUSTOM_HEADER`.

## 6.1. Auth behavior разных источников

Решение: `WebhookSource` должен поддерживать источники как с обязательным auth header, так и без него.

Поддерживаемые `authType` для MVP/целевой модели:

- `NONE`;
- `API_KEY`;
- `CUSTOM_HEADER`;
- `PAYLOAD_SECRET`;
- `JWT`;
- `HMAC`.

Telegram-подобный сценарий покрывается через `CUSTOM_HEADER` и `authHeaderName`.

VK-подобные особенности не реализуются в MVP отдельными костылями. Для универсального сценария остается `PAYLOAD_SECRET` и `authPayloadJsonPath`. Детальную VK-специфику можно рассмотреть после MVP.

## 7. Формат raw-события

Решение: для MVP используется envelope с raw payload и metadata.

## 8. Формат времени и ID

Решение:

- `UUID` для `eventId`;
- ISO-8601 UTC для времени;
- `correlationId` приходит из header или генерируется Gateway.

## 9. Redis при недоступности

Рассмотренные варианты:

- fail-open: продолжать принимать события и полагаться на downstream-идемпотентность;
- fail-closed: возвращать `503`, чтобы не принимать потенциальные дубликаты.

Решение: fail-open с degraded-mode метрикой и структурированным логом.

Для webhook-платформы повторная обработка обычно менее опасна, чем отказ приема важного события.

## 10. Нужен ли общий parent pom

Решение: общий parent pom не используется. Каждый сервис полностью независим.

## 11. OpenAPI

Решение: OpenAPI генерируется из кода через springdoc.

Для MVP:

- Gateway — OpenAPI нужен;
- Audit API — OpenAPI нужен;
- Router — OpenAPI не нужен, потому что нет публичного REST API кроме actuator.

Snapshot `openapi.json` сохраняется позже.

## 12. Тестовая стратегия первого этапа

Решение: сделать минимум для MVP:

- unit-тесты для дедупликации;
- integration-тест Gateway + Kafka + Redis через Testcontainers;
- integration-тест Router + Kafka;
- integration-тест Audit API + PostgreSQL.

Нужно подтвердить, что Testcontainers можно использовать локально.

## 13. Kafka topics

Решение: topics создаются вручную или infra/init-скриптом. Приложения topics не создают.

Начальный набор:

```text
raw.webhooks.v1
audit.events.v1
platform.source-config.v1
platform.route-config.v1
router.dlq.v1
router.retry.1m.v1
router.retry.5m.v1
router.retry.30m.v1
generic_events-dev1
tg_updates-dev1
```

Audit API позже может получить валидацию существования target topic.

## 14. Secrets

Решение: `secretReference` хранит имя environment variable.

Пример:

```text
TELEGRAM_PROD_WEBHOOK_SECRET
```

Секрет не хранится в БД.

## 15. Accepted audit event

Решение: Gateway публикует `ACCEPTED` audit event в `audit.events.v1` после успешной публикации raw event.

Audit API читает `audit.events.v1` и создает/обновляет запись события в PostgreSQL.

## 16. Maven coordinates

Решение:

```text
groupId = ru.highload
```

```text
artifactId:
  webhook-gateway
  event-router
  event-audit-api
```

## 17. Локальные порты

Решение:

```text
Gateway   = 8080
Router    = 8081
Audit API = 8082
```

Router использует порт для actuator endpoints.

## 18. Локальные secrets

Решение: реальные значения секретов передаются через env vars и не коммитятся.

Минимальный набор для MVP:

```text
GENERIC_DEV_API_KEY
TELEGRAM_PROD_WEBHOOK_SECRET
```

Для документации можно добавить `.env.example`, но без реальных секретов.

## 19. Seed начальных конфигураций

Решение: начальные source/routing configs для `generic` и Telegram создаются через Liquibase seed data в сервисе Event Audit API.

Это позволит запускать локальную среду без ручного заполнения БД.

## 20. Generic webhook format

Решение: использовать фиксированный тестовый формат:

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

`GenericNormalizer` переносит эти поля в единую модель события.
