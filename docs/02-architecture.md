# Архитектура и схема компонентов

## 1. Общая схема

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

## 2. Компоненты

### 2.1. Webhook Gateway

Отвечает за быстрый прием HTTP webhook-запросов, авторизацию источника, базовую валидацию, rate limiting, первичную дедупликацию и надежную публикацию raw-события в Kafka.

Gateway не выполняет тяжелую бизнес-обработку. Это позволяет держать latency низкой и масштабировать прием входящего трафика горизонтально.

### 2.2. Event Router

Отвечает за асинхронную обработку raw-событий:

- нормализацию payload;
- определение `eventType`;
- выбор маршрута;
- публикацию в целевые topics;
- retry;
- DLQ;
- идемпотентность.

Router масштабируется через Kafka consumer group. Максимальный параллелизм ограничен количеством partitions входного topic.

### 2.3. Event Audit API

Отвечает за хранение состояния обработки, поиск событий, просмотр DLQ, управление источниками, правилами маршрутизации и replay-командами.

Audit API является владельцем PostgreSQL-схемы для аудита и конфигурации.

## 3. Владение данными

- Webhook Gateway не работает напрямую с PostgreSQL.
- Event Router не записывает напрямую в базу Event Audit API.
- Event Audit API является владельцем audit/configuration database.
- Межсервисная передача статусов выполняется через Kafka.
- Redis используется Gateway как быстрое временное хранилище дедупликации и rate limiting.

Такое разделение снижает связанность и позволяет независимо масштабировать сервисы.

## 4. Динамическое обновление конфигурации

Подключение нового источника поддерживаемого типа не требует перезапуска сервисов.

Процесс:

1. Event Audit API сохраняет источник или routing rule в PostgreSQL, в схеме `audit`.
2. Event Audit API публикует изменение через transactional outbox.
3. Изменение попадает в Kafka compacted topics:
   - `platform.source-config.v1`;
   - `platform.route-config.v1`.
4. Gateway и Router читают compacted topics.
5. Gateway и Router обновляют локальные in-memory caches.

Gateway и Router не делают database lookup на каждый webhook или каждое Kafka-сообщение. Это снижает latency и убирает PostgreSQL из hot path.

Новый деплой нужен только если появляется новый код:

- новый тип нормализатора в Router;
- новый способ авторизации в Gateway;
- новая логика маршрутизации, которую нельзя выразить конфигурацией.

## 5. Readiness при загрузке конфигурации

Gateway и Router зависят от конфигурации из Kafka compacted topics.

До первичной загрузки snapshot из:

- `platform.source-config.v1`;
- `platform.route-config.v1`;

сервис должен стартовать, но readiness должен быть `DOWN`.

После загрузки initial config snapshot readiness становится `UP`.

Это не дает Kubernetes направлять webhook-трафик в Gateway и Kafka-сообщения в Router до того, как сервис готов корректно применять актуальную конфигурацию.
