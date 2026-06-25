# Платформа приема и маршрутизации webhook-событий

## 1. Назначение системы

Платформа является единым интеграционным шлюзом для приема webhook-событий от внешних систем: Telegram, Яндекс Мессенджера, Jira, GitLab, CRM и других источников.

Система:

- принимает HTTP-запросы;
- идентифицирует и авторизует источник;
- проверяет подпись запроса;
- валидирует и нормализует payload;
- защищает от повторной обработки одинаковых событий;
- публикует события в Kafka;
- маршрутизирует нормализованные события внутренним потребителям;
- хранит историю обработки;
- поддерживает retry, DLQ и повторный запуск событий.

Ключевая гарантия: Webhook Gateway возвращает `202 Accepted` только после подтверждения записи события Kafka-брокерами, но не ожидает нормализации, маршрутизации и аудита.

## 2. Функциональные требования

### 2.1. Webhook Gateway

- Принимать `POST /api/v1/webhooks/{sourceKey}`.
- Идентифицировать источник по `sourceKey`.
- Поддерживать API key, JWT и HMAC-аутентификацию.
- Для HMAC проверять подпись исходного тела запроса и timestamp.
- Защищать HMAC-запросы от replay-атак.
- Применять rate limiting отдельно для каждого источника.
- Ограничивать размер HTTP body.
- Выполнять базовую проверку структуры запроса.
- Извлекать `externalEventId`.
- Выполнять быструю дедупликацию через Redis.
- Публиковать исходное событие в `raw.webhooks.v1`.
- Возвращать `202 Accepted` только после получения Kafka acknowledgment.
- Передавать `eventId`, `correlationId`, HTTP-заголовки и технические метаданные.
- Не ожидать завершения нормализации и маршрутизации.

### 2.2. Event Router

- Читать события из `raw.webhooks.v1`.
- Выбирать нормализатор по источнику.
- Преобразовывать payload в единую модель события.
- Определять тип события и маршрут.
- Публиковать нормализованное событие в целевой Kafka topic.
- Использовать consumer groups.
- Управлять Kafka offsets вручную.
- Поддерживать retry с задержкой.
- Разделять временные и постоянные ошибки.
- После исчерпания попыток помещать событие в DLQ.
- Обеспечивать идемпотентную обработку.
- Публиковать изменения статуса обработки в audit topic.

### 2.3. Event Audit API

- Хранить текущее состояние события.
- Хранить историю попыток обработки.
- Предоставлять поиск и фильтрацию событий.
- Показывать источник, тип, статус, количество попыток и последнюю ошибку.
- Предоставлять просмотр DLQ-событий.
- Хранить конфигурацию источников.
- Хранить правила маршрутизации.
- Позволять повторно запускать обработку ошибочного события.
- Публиковать конфигурационные изменения и replay-команды через transactional outbox.

## 3. Нефункциональные требования

Предлагаемые целевые показатели для учебного проекта:

- доступность Webhook Gateway: `99.9%`;
- Gateway latency:
  - p95 менее `100 ms`;
  - p99 менее `250 ms`;
- устойчивая нагрузка MVP: `2 000 RPS`;
- кратковременный пик: `10 000 RPS` в течение 60 секунд;
- отсутствие потери событий, для которых клиент получил `202 Accepted`;
- at-least-once доставка на входе;
- effectively-once обработка внутри Kafka-контура;
- горизонтальное масштабирование всех сервисов;
- отсутствие обязательного локального состояния в экземплярах приложений;
- graceful shutdown без потери незакоммиченных сообщений;
- обратная совместимость схем событий;
- структурированные логи с correlation ID;
- метрики latency, throughput, error rate, Kafka consumer lag и DLQ;
- readiness и liveness probes;
- запрет вывода секретов и чувствительных payload в логи.

Строгое exactly-once поведение одновременно между HTTP, Redis, Kafka и PostgreSQL потребовало бы распределенной транзакции. В проекте вместо этого используются:

- Kafka transactions;
- уникальные ограничения PostgreSQL;
- Redis-дедупликация;
- идемпотентные consumers;
- повторная обработка с тем же идентификатором события.

## 4. Архитектурная схема

```mermaid
flowchart LR
    EXT["Webhook providers"] --> LB["Ingress / Load Balancer"]
    LB --> GW["Webhook Gateway"]

    GW --> REDIS["Redis<br/>rate limit + dedup"]
    GW --> RAW["Kafka<br/>raw.webhooks.v1"]

    RAW --> ROUTER["Event Router"]
    ROUTER --> TARGET["Kafka<br/>target topics"]
    ROUTER --> RETRY["Kafka<br/>retry topics"]
    RETRY --> ROUTER
    ROUTER --> DLQ["Kafka<br/>router.dlq.v1"]
    ROUTER --> AUDIT_TOPIC["Kafka<br/>audit.events.v1"]

    AUDIT_TOPIC --> AUDIT["Event Audit API"]
    DLQ --> AUDIT
    AUDIT --> PG["PostgreSQL"]

    AUDIT --> OUTBOX["PostgreSQL outbox"]
    OUTBOX --> CONFIG["Kafka compacted<br/>source-config / route-config"]
    OUTBOX --> REPLAY["Kafka<br/>replay.commands.v1"]

    CONFIG --> GW
    CONFIG --> ROUTER
    REPLAY --> ROUTER

    PROM["Prometheus"] --> GW
    PROM --> ROUTER
    PROM --> AUDIT
    GRAFANA["Grafana"] --> PROM
```

### 4.1. Владение данными

- Webhook Gateway не работает напрямую с PostgreSQL.
- Event Router не записывает напрямую в базу Event Audit API.
- Event Audit API является владельцем audit/configuration database.
- Межсервисная передача статусов выполняется через Kafka.
- Redis используется Gateway как быстрое временное хранилище дедупликации и rate limiting.

Такое разделение снижает связанность и позволяет независимо масштабировать сервисы.

## 5. Сценарий прохождения события

1. Внешняя система отправляет webhook.
2. Ingress направляет запрос в один из экземпляров Webhook Gateway.
3. Gateway генерирует или принимает `correlationId`.
4. Gateway находит конфигурацию источника в локальном кэше.
5. Gateway проверяет API key, JWT или HMAC-подпись.
6. Gateway применяет rate limit.
7. Gateway проверяет размер и обязательные поля запроса.
8. Gateway извлекает `externalEventId`.
9. Gateway выполняет Redis-команду:

   ```text
   SET dedup:{source}:{externalEventId} token NX EX ttl
   ```

10. Если ключ уже существует, Gateway возвращает идемпотентный `202 Accepted`.
11. Если событие новое, Gateway публикует его в Kafka:
    - `acks=all`;
    - `enable.idempotence=true`;
    - `min.insync.replicas >= 2`.
12. Только после Kafka acknowledgment Gateway возвращает `202 Accepted`.
13. Event Router получает событие и начинает Kafka transaction.
14. Router нормализует payload и выбирает маршрут.
15. Нормализованное событие и audit status публикуются в рамках Kafka transaction.
16. Offset исходного события фиксируется в той же транзакции.
17. При временной ошибке событие транзакционно перемещается в retry topic.
18. При постоянной ошибке или исчерпании попыток событие помещается в DLQ.
19. Event Audit API получает status events и обновляет PostgreSQL.
20. При replay Event Audit API записывает команду в outbox.
21. Outbox publisher отправляет команду в `replay.commands.v1`.

### 5.1. Сценарии сбоя Gateway

- Сбой до публикации Kafka: `202` не возвращен, источник должен повторить запрос.
- Сбой после публикации, но до HTTP-ответа: источник может повторить запрос; Redis или downstream-идемпотентность устранят дубликат.
- Kafka недоступна: Gateway возвращает `503`, но не `202`.
- Redis недоступен: политика должна быть конфигурируемой. Для надежности предпочтительнее продолжить публикацию в Kafka, полагаясь на downstream-идемпотентность, чем потерять событие.

Redis является оптимизацией, а не единственным механизмом надежности.

## 6. Единая модель события

Пример контракта:

```json
{
  "eventId": "01900000-0000-7000-8000-000000000001",
  "source": "gitlab",
  "externalEventId": "external-123",
  "eventType": "merge_request.updated",
  "occurredAt": "2026-06-25T10:00:00Z",
  "receivedAt": "2026-06-25T10:00:01Z",
  "correlationId": "01900000-0000-7000-8000-000000000002",
  "payload": {},
  "metadata": {
    "sourceKey": "gitlab-production",
    "contentType": "application/json"
  },
  "schemaVersion": 1
}
```

Требования к полям:

- `eventId` — внутренний глобально уникальный идентификатор;
- `source` — тип внешней системы;
- `externalEventId` — идентификатор события во внешней системе;
- `eventType` — нормализованный тип;
- `occurredAt` — время возникновения у источника;
- `receivedAt` — время приема Gateway;
- `correlationId` — идентификатор трассировки;
- `payload` — нормализованные бизнес-данные;
- `metadata` — технические и дополнительные данные;
- `schemaVersion` — версия контракта.

## 7. Kafka topics и партиционирование

| Topic | Назначение | Retention |
|---|---|---:|
| `raw.webhooks.v1` | Исходные webhook-события | 3–7 дней |
| `events.telegram.v1` | Нормализованные события Telegram | По требованиям потребителей |
| `events.gitlab.v1` | Нормализованные события GitLab | По требованиям потребителей |
| `events.jira.v1` | Нормализованные события Jira | По требованиям потребителей |
| `router.retry.1m.v1` | Первый retry | Несколько дней |
| `router.retry.5m.v1` | Второй retry | Несколько дней |
| `router.retry.30m.v1` | Третий retry | Несколько дней |
| `router.dlq.v1` | Необработанные события | 30–90 дней |
| `audit.events.v1` | Изменения статусов | 7–30 дней |
| `replay.commands.v1` | Команды повторной обработки | 7 дней |
| `platform.source-config.v1` | Конфигурация источников | Compacted |
| `platform.route-config.v1` | Правила маршрутизации | Compacted |

Для MVP достаточно трех фиксированных retry-уровней. Универсальный scheduler для произвольной задержки не требуется.

### 7.1. Ключ `raw.webhooks.v1`

```text
sourceKey:externalEventId
```

Преимущества:

- одинаковый webhook попадает в одну partition;
- сохраняется порядок повторных доставок одного события;
- при случайных external ID нагрузка распределяется равномерно.

### 7.2. Ключ целевых topics

```text
sourceKey:aggregateId
```

Примеры:

```text
gitlab:project-123
jira:issue-PROJ-42
telegram:chat-987
```

Это сохраняет порядок событий одного бизнес-объекта. Если `aggregateId` неизвестен, используется:

```text
sourceKey:externalEventId
```

Для MVP предлагается создать 12 partitions. Увеличивать их количество следует на основании реального throughput и времени обработки.

## 8. Модель PostgreSQL

### 8.1. `webhook_source`

```text
id
source_key                 unique
display_name
enabled
auth_type
secret_reference
rate_limit_per_second
max_payload_bytes
external_id_json_path
created_at
updated_at
version
```

В production следует хранить ссылку на Kubernetes Secret или Vault, а не открытый секрет. Для локального MVP допустимо зашифрованное значение.

### 8.2. `routing_rule`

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

### 8.3. `event`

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

### 8.4. `event_processing_attempt`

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

### 8.5. `outbox_event`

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

### 8.6. Индексы

- уникальный индекс `(source_id, external_event_id)`;
- индекс `(status, received_at DESC)`;
- индекс `(event_type, received_at DESC)`;
- индекс `(correlation_id)`;
- partial index для `status = 'DLQ'`;
- BRIN по `received_at` при большом объеме истории.

## 9. Модель Redis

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

## 10. API-контракты

### 10.1. Webhook Gateway

```http
POST /api/v1/webhooks/{sourceKey}
X-API-Key: ...
X-Webhook-Signature: ...
X-Webhook-Timestamp: ...
X-Correlation-ID: ...
Content-Type: application/json
```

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

### 10.2. Event Audit API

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
HTTP/1.1 202 Accepted
```

## 11. Структура Gradle-проекта

Рекомендуется Gradle Kotlin DSL:

```text
webhooks-service/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/
├── services/
│   ├── webhook-gateway/
│   ├── event-router/
│   └── event-audit-api/
├── libraries/
│   ├── event-contracts/
│   ├── kafka-support/
│   ├── observability-support/
│   └── test-support/
├── deploy/
│   ├── docker/
│   ├── compose/
│   ├── kubernetes/
│   └── monitoring/
├── load-tests/
│   ├── k6/
│   └── datasets/
└── docs/
    ├── architecture.md
    ├── adr/
    └── openapi/
```

Не следует создавать большой `common`-модуль со всей бизнес-логикой.

Общими могут быть:

- Kafka event envelope;
- correlation ID support;
- observability support;
- тестовая инфраструктура;
- сгенерированные event contracts.

Для MVP события можно сериализовать в JSON с обязательным `schemaVersion`. Schema Registry и Avro или Protobuf следует добавить после реализации рабочего end-to-end сценария.

## 12. План реализации MVP

### Этап 1. Инфраструктурный каркас

- Gradle multi-project.
- Docker Compose с Kafka, PostgreSQL и Redis.
- Три Spring Boot приложения.
- Spring Boot Actuator.
- Readiness и liveness probes.
- Структурированные JSON-логи.
- Correlation ID.
- Testcontainers.

### Этап 2. Gateway happy path

- Универсальный webhook endpoint.
- API key authentication.
- Ограничение размера body.
- Redis-дедупликация.
- Публикация в `raw.webhooks.v1`.
- Kafka acknowledgment перед `202`.
- Интеграционные тесты Redis и Kafka.

### Этап 3. Event Router

- Kafka consumer с ручным управлением offset.
- Нормализаторы Telegram и GitLab.
- Единая модель события.
- Маршрутизация на основании конфигурации.
- Kafka transactions.
- Публикация в целевые topics.
- Тесты повторной доставки и rebalance.

### Этап 4. Retry и DLQ

- Классификация ошибок на transient и permanent.
- Retry topics `1m`, `5m`, `30m`.
- DLQ.
- Сохранение original topic, partition, offset и error metadata.
- Тесты исчерпания retry.

### Этап 5. Event Audit API

- Liquibase migrations.
- Consumer `audit.events.v1`.
- Хранение событий и попыток.
- REST API поиска.
- Просмотр DLQ.
- Уникальное ограничение дедупликации.

### Этап 6. Конфигурация и replay

- CRUD источников и маршрутов.
- Transactional outbox.
- Compacted config topics.
- Replay commands.
- Версионирование конфигурации.

### Этап 7. Production readiness

- HMAC и JWT.
- Prometheus metrics.
- Grafana dashboards.
- Kubernetes manifests.
- Graceful shutdown.
- PodDisruptionBudget.
- Нагрузочные тесты.
- Fault-тесты.

## 13. План нагрузочного тестирования

Основной инструмент для HTTP-нагрузки — k6. Для контроля доставки используется отдельный Kafka consumer.

### 13.1. Baseline

```text
500 RPS
10 минут
```

Цель: определить базовые latency и потребление ресурсов.

### 13.2. Целевая нагрузка

```text
2 000 RPS
30 минут
```

Цель: проверить устойчивую работу без роста consumer lag и ошибок.

### 13.3. Spike

```text
2 000 RPS -> 10 000 RPS -> 2 000 RPS
пик длится 60 секунд
```

Цель: проверить обработку резкого пика, rate limiting и восстановление очередей.

### 13.4. Duplicate storm

```text
50% запросов имеют одинаковый externalEventId
```

Цель: проверить Redis-дедупликацию, PostgreSQL unique constraint и нагрузку от повторов.

### 13.5. Kafka slowdown

- искусственно увеличить broker latency;
- остановить один broker;
- проверить поведение при недостаточном ISR;
- проверить отсутствие подтвержденных, но потерянных событий.

### 13.6. Router slowdown

- добавить задержку нормализации;
- наблюдать consumer lag;
- проверить восстановление после снятия нагрузки;
- определить необходимое число Router replicas.

### 13.7. Poison message

- отправить некорректный payload;
- проверить классификацию ошибки;
- проверить retry и DLQ;
- убедиться, что одна partition не блокируется навсегда.

### 13.8. Pod termination

- удалить Gateway и Router pods под нагрузкой;
- проверить graceful shutdown;
- проверить повторную доставку;
- проверить отсутствие потери подтвержденных событий.

### 13.9. Контролируемые метрики

- HTTP RPS;
- p50, p95 и p99 latency;
- количество `202`, `429`, `4xx`, `5xx`;
- Kafka produce latency;
- Kafka consumer lag;
- records processed per second;
- retry rate;
- DLQ size;
- Redis latency и dedup hit ratio;
- PostgreSQL transaction latency;
- JVM heap;
- GC pause;
- CPU;
- количество принятых HTTP-событий;
- количество событий в целевых topics и DLQ.

Основной критерий надежности:

```text
Количество уникальных событий с HTTP 202
=
Количество уникальных событий в target topics
+
Количество уникальных событий в DLQ
```

## 14. Возможные проблемы и архитектурные компромиссы

### 14.1. Redis и Kafka не атомарны

Если сначала записать dedup key, а затем произойдет сбой Kafka, событие может временно оказаться заблокированным.

Решение MVP:

- сначала создавать короткоживущее состояние `PROCESSING`;
- публиковать событие в Kafka;
- после подтверждения менять состояние на `PUBLISHED`;
- удалять ключ при известной ошибке публикации;
- устанавливать TTL;
- сохранять downstream-идемпотентность как обязательную защиту.

### 14.2. Быстрый ответ и надежность

Ответ до Kafka acknowledgment уменьшает latency, но нарушает требование отсутствия потери подтвержденных событий.

Компромисс:

- ожидать только durable Kafka publish;
- не ожидать Event Router и Event Audit API.

### 14.3. Retry topics и порядок событий

Пока одно событие находится в retry, следующие события того же aggregate могут быть обработаны раньше.

Возможные решения:

- принять это ограничение для MVP;
- блокировать aggregate;
- использовать state store;
- выполнять retry внутри partition с уменьшением throughput.

Для MVP отсутствие строгого порядка при retry следует явно документировать.

### 14.4. Event Audit API отстает от Kafka

Из-за асинхронной обработки сразу после `202` событие может еще не отображаться в поиске.

Это ожидаемая eventual consistency. Целевая задержка аудита должна составлять не более нескольких секунд при нормальной нагрузке.

### 14.5. JSON против Avro или Protobuf

JSON проще для MVP и диагностики, но:

- занимает больше места;
- требует runtime-валидации;
- хуже контролирует совместимость схем.

Начальный вариант:

- JSON;
- обязательный `schemaVersion`;
- JSON Schema tests.

Следующий этап:

- Avro или Protobuf;
- Schema Registry;
- compatibility checks в CI.

### 14.6. Большие payload

Kafka плохо подходит для многомегабайтных сообщений.

Для MVP следует ограничить body, например, до 1 MB.

Для больших payload позднее можно применить claim-check pattern:

- payload сохраняется в S3 или MinIO;
- Kafka-сообщение содержит ссылку, размер и checksum.

### 14.7. Рост audit database

Полные payload и история попыток быстро увеличивают PostgreSQL.

Возможные оптимизации:

- партиционирование таблиц по времени;
- retention policy;
- архивирование payload;
- BRIN-индексы;
- object storage для старых payload.

В MVP это следует предусмотреть в модели, но не реализовывать до появления измеримой необходимости.

### 14.8. Горячие partitions

Если ключ партиционирования имеет низкую кардинальность, отдельная partition может стать узким местом.

Меры:

- использовать `externalEventId` для raw events;
- использовать достаточно распределенный `aggregateId`;
- контролировать распределение records по partitions;
- не увеличивать число partitions без оценки порядка и стоимости rebalance.

### 14.9. Ручное управление offsets

Простой manual acknowledgment не устраняет окно между публикацией результата и commit offset.

Для Event Router предпочтительны Kafka transactions:

- результат публикуется транзакционно;
- offset входного сообщения включается в ту же транзакцию;
- downstream consumers используют `isolation.level=read_committed`.

### 14.10. Конфигурация источников

Обращение к PostgreSQL на каждый webhook ограничит throughput и создаст зависимость Gateway от базы.

Решение:

- Event Audit API хранит конфигурацию;
- изменения публикуются в compacted Kafka topic;
- Gateway и Router поддерживают локальный in-memory cache;
- после рестарта состояние восстанавливается чтением compacted topic.

## 15. Основные архитектурные решения MVP

1. Gateway подтверждает запрос только после `acks=all`.
2. Redis ускоряет дедупликацию, но не является единственным источником истины.
3. PostgreSQL unique constraint обеспечивает долговременную дедупликацию.
4. Event Router использует Kafka transactions и `read_committed`.
5. Retry реализуется фиксированными retry topics.
6. Конфигурация распространяется через compacted Kafka topics.
7. Event Audit API использует transactional outbox для команд и конфигурационных событий.
8. JSON и `schemaVersion` используются до внедрения Schema Registry.
9. Все сервисы stateless и масштабируются горизонтально.
10. Сложные оптимизации добавляются только после измерения реальных узких мест.
