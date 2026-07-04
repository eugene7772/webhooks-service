# Модель данных PostgreSQL и Redis

## 1. PostgreSQL

## 1.1. Локальные параметры подключения

Для локальной разработки используется существующий PostgreSQL:

```text
url      = jdbc:postgresql://localhost:5432/postgres
login    = postgres
password = ghwnj4l5kjtbnw
```

Эти credentials предназначены только для локальной учебной среды. В production-профиле пароль не должен храниться в Git и должен передаваться через Kubernetes Secret, Vault или переменные окружения.

## 1.2. Разделение схем по сервисам

В MVP используется одна database `postgres`, но отдельные PostgreSQL schemas для сервисов:

```text
gateway
router
audit
```

Базовое правило владения данными:

- Webhook Gateway использует только схему `gateway`.
- Event Router использует только схему `router`.
- Event Audit API использует только схему `audit`.
- Сервис не читает и не изменяет таблицы чужой схемы.

На старте Gateway и Router могут не иметь собственных таблиц, если их состояние полностью хранится в Redis и Kafka. Схемы все равно стоит создать заранее, чтобы сохранить независимость конфигураций и миграций.

Liquibase changelog должен быть отдельным для каждого сервиса.

Префикс `event_` в именах схем не нужен: он дублирует предметную область и ухудшает читаемость. Короткие имена `gateway`, `router`, `audit` лучше соответствуют именам сервисов.

## 1.3. Хранение конфигурации источников

Конфигурация источников и правил маршрутизации хранится в PostgreSQL, в схеме `audit`.

Event Audit API является владельцем этих таблиц:

- `webhook_source`;
- `routing_rule`;
- `outbox_event`.

Gateway и Router не должны читать эти таблицы напрямую. После изменения конфигурации Event Audit API публикует событие через transactional outbox в Kafka compacted topics:

- `platform.source-config.v1`;
- `platform.route-config.v1`.

Gateway и Router читают compacted topics и поддерживают локальный in-memory cache конфигурации.

Такой вариант сложнее, чем хранение в `application.yml`, но лучше демонстрирует:

- владение данными одним сервисом;
- асинхронное распространение конфигурации;
- независимое масштабирование Gateway и Router;
- отсутствие обращения к PostgreSQL на каждый webhook-запрос.

### 1.4. `webhook_source`

```text
id
source_key                 unique
display_name
enabled
auth_type
auth_header_name
auth_payload_json_path
secret_reference
rate_limit_per_second
max_payload_bytes
external_id_json_path
created_at
updated_at
version
```

В production следует хранить ссылку на Kubernetes Secret или Vault, а не открытый секрет.

Для локального MVP `secret_reference` хранит имя environment variable, в которой находится значение секрета.

Пример:

```text
secret_reference = TELEGRAM_PROD_WEBHOOK_SECRET
```

В БД сам секрет не хранится.

`auth_type` определяет, требуется ли авторизация и как именно Gateway должен проверять запрос:

| auth_type | Поведение |
|---|---|
| `NONE` | Авторизационный токен не требуется |
| `API_KEY` | Проверяется стандартный API key header |
| `CUSTOM_HEADER` | Проверяется конкретный header из `auth_header_name` |
| `PAYLOAD_SECRET` | Проверяется значение внутри payload по `auth_payload_json_path` |
| `JWT` | Проверяется JWT |
| `HMAC` | Проверяется подпись body, timestamp и защита от replay |

Пример Telegram:

```text
auth_type        = CUSTOM_HEADER
auth_header_name = X-Telegram-Bot-Api-Secret-Token
secret_reference = TELEGRAM_PROD_WEBHOOK_SECRET
```

Пример VK-подобного источника с секретом внутри payload:

```text
auth_type              = PAYLOAD_SECRET
auth_header_name       = null
auth_payload_json_path = $.secret
secret_reference       = VK_PROD_CALLBACK_SECRET
```

Пример источника без авторизации:

```text
auth_type        = NONE
auth_header_name = null
secret_reference = null
```

### 1.5. `routing_rule`

```text
id
source_id
event_type_pattern
target_topic
partition_key_json_path
enabled
priority
created_at
updated_at
version
```

### 1.6. `event`

```text
id                         UUID, PK
source_id
external_event_id
event_type
correlation_id
occurred_at
received_at
status
attempt_count
target_topic
schema_version
payload                    JSONB
metadata                   JSONB
last_error_code
last_error_message
created_at
updated_at

UNIQUE(source_id, external_event_id)
```

Уникальное ограничение является долговременной защитой от дубликатов.

### 1.7. `event_processing_attempt`

```text
id
event_id
attempt_number
status
consumer_group
consumer_instance
started_at
finished_at
error_type
error_message
metadata                   JSONB
```

### 1.8. `outbox_event`

```text
id
aggregate_type
aggregate_id
event_type
payload                    JSONB
created_at
published_at
attempt_count
```

### 1.9. Индексы

- уникальный индекс `(source_id, external_event_id)`;
- индекс `(status, received_at DESC)`;
- индекс `(event_type, received_at DESC)`;
- индекс `(correlation_id)`;
- partial index для `status = 'DLQ'`;
- BRIN по `received_at` при большом объеме истории.

## 2. Redis

Основные ключи:

```text
dedup:{sourceKey}:{externalEventId}
rate:{sourceKey}:{window}
hmac-nonce:{sourceKey}:{nonce}
```

Пример значения dedup key:

```json
{
  "eventId": "01900000-0000-7000-8000-000000000001",
  "status": "PUBLISHED"
}
```

Предлагаемый TTL:

- dedup: от 24 часов до 7 дней;
- HMAC nonce: допустимое окно подписи, например 5 минут;
- rate-limit keys: размер окна rate limiter.

Rate limiting следует реализовать как token bucket через Lua script, чтобы проверка и изменение счетчиков были атомарными.

## 3. Retention audit payload

Для MVP retention payload в Audit DB:

```text
30 дней
```

Это нужно для replay из PostgreSQL `audit.event.payload`, потому что Kafka raw topic имеет ограниченный retention.

Позже можно добавить:

- партиционирование таблиц по времени;
- автоматическую очистку старых payload;
- перенос больших payload в object storage.
