# Post-MVP backlog

Этот файл фиксирует доработки, которые не нужно усложнять в MVP, но которые важно сделать после базовой демонстрации платформы.

Цель MVP: показать полный путь события через Gateway → Kafka → Router → target topic → Audit API, дедупликацию, конфигурацию через Kafka, retry/DLQ и базовую observability.

## P1. Надежность доставки и Kafka

### Kafka transactions в Event Router

В MVP Router использует manual ack и подтверждает offset только после успешной публикации результата в target/retry/DLQ topic.

После MVP нужно рассмотреть Kafka transactions:

- атомарно связывать consume offset и produce target/audit/retry/DLQ events;
- включить `transactional.id` для producer;
- использовать `read_committed` у downstream consumers;
- проверить влияние на latency и throughput.

Зачем: уменьшить риск дублей между consume и produce при падении Router между публикацией и commit offset.

Компромисс: Kafka transactions повышают надежность, но усложняют конфигурацию, диагностику и могут снизить throughput.

### Production retry без блокировки consumer thread

В MVP retry envelope содержит `notBefore`, а retry listener ждет наступления времени внутри consumer thread.

После MVP нужно заменить это на неблокирующую механику:

- retry topics с разными consumer groups и scheduled poll/pause/resume;
- Kafka delay через отдельный scheduler service;
- Redis/ZSet или PostgreSQL table для delayed retries;
- либо Kafka Streams / external scheduler, если это оправдано нагрузкой.

Зачем: при больших задержках и высоком трафике блокировка consumer thread снижает пропускную способность и мешает rebalance.

### Идемпотентность Router на уровне PostgreSQL/Redis

В MVP Gateway делает первичную дедупликацию, а Router проектно считается идемпотентным.

После MVP нужно добавить явное хранилище idempotency для Router:

- ключ `sourceKey + externalEventId + routeId`;
- статус обработки: `ROUTING`, `ROUTED`, `DLQ`;
- защита от повторной публикации в target topic;
- повторная публикация audit event должна быть безопасной.

Зачем: Kafka at-least-once почти всегда допускает повторную доставку.

### DLQ replay

В MVP DLQ events публикуются в `router.dlq.v1`, а Audit API хранит payload.

После MVP нужно реализовать:

- REST endpoint в Audit API для replay;
- replay из `audit.event.payload`, потому что Kafka retention ограничен;
- запись audit status `REPLAY_REQUESTED`;
- повторную публикацию в `raw.webhooks.v1` или отдельный replay topic;
- защиту от бесконечного replay-loop.

Зачем: операционная поддержка должна уметь возвращать ошибочные события в обработку без ручного вмешательства в Kafka.

## P1. Конфигурация источников и маршрутов

### CRUD API для source configs и routing rules

В MVP Audit API читает seed data из Liquibase и публикует snapshot конфигурации.

После MVP нужно добавить:

- создание/изменение/выключение источника;
- создание/изменение/выключение routing rule;
- валидацию topic existence;
- версионирование конфигурации;
- аудит изменений конфигурации;
- optimistic locking по `version`.

Зачем: подключение нового источника должно выполняться без перезапуска сервисов и без ручного SQL.

### Transactional outbox для публикации конфигурации

В MVP snapshot конфигурации публикуется из Audit API при старте приложения.

После MVP нужно реализовать transactional outbox:

- изменение source/routing config и запись outbox event в одной DB transaction;
- отдельный publisher читает outbox и публикует compacted Kafka events;
- retries и статус публикации outbox event;
- защита от двойной публикации через idempotent key.

Зачем: изменение конфигурации в БД и публикация в Kafka должны быть согласованы.

### Строгая загрузка config snapshot

В MVP readiness Gateway/Router переключается в `UP` после получения config event.

После MVP нужно сделать строгий initial snapshot:

- читать compacted topic до текущего end offset;
- только после этого переводить readiness в `UP`;
- учитывать tombstone-сообщения;
- добавить метрику `config_cache_loaded`.

Зачем: сервис не должен принимать/маршрутизировать события на неполной конфигурации.

## P1. Security

### Полная поддержка auth modes

В MVP заложены `NONE`, `API_KEY`, `CUSTOM_HEADER`, `PAYLOAD_SECRET`, частично реализована проверка через header/env secret.

После MVP нужно добавить:

- HMAC verification;
- JWT verification;
- payload secret extraction для источников без auth header;
- secret rotation;
- запрет `NONE` для production sources;
- разные политики auth по environment.

Зачем: разные внешние системы используют разные механизмы подписи и авторизации.

### Управление секретами

В MVP `secretReference` указывает имя environment variable, например `TELEGRAM_PROD_WEBHOOK_SECRET`.

После MVP нужно:

- подключить Kubernetes Secrets;
- рассмотреть Vault/Secret Manager;
- добавить hot reload секретов или controlled restart;
- исключить попадание секретов в логи, audit и метрики.

Зачем: секреты не должны храниться в PostgreSQL и не должны попадать в конфигурационные Kafka topics.

### Rate limiting по источнику

В MVP rate limiting заложен архитектурно, но требует полноценной реализации.

После MVP:

- Redis token bucket по `sourceKey`;
- разные лимиты по source config;
- отдельные лимиты на unknown source;
- метрики rejected requests;
- graceful degradation при недоступности Redis.

Зачем: Gateway должен защищать Kafka и downstream от пиков и ошибочных интеграций.

## P2. Observability

### Метрики Prometheus/Grafana

В MVP Actuator и Prometheus endpoint подключены.

После MVP нужно добавить прикладные метрики:

- `webhook_requests_total`;
- `webhook_accepted_total`;
- `webhook_duplicates_total`;
- `webhook_rejected_total`;
- `router_events_routed_total`;
- `router_retry_scheduled_total`;
- `router_dlq_total`;
- `router_processing_latency`;
- `gateway_publish_latency`;
- `audit_consumer_lag`;
- `config_cache_size`;
- `config_cache_loaded`;
- Kafka consumer lag dashboards.

Зачем: без прикладных метрик невозможно доказать highload-свойства системы и искать узкие места.

### Структурированные логи и tracing

После MVP нужно:

- JSON logs;
- обязательные поля `correlationId`, `eventId`, `sourceKey`, `externalEventId`;
- MDC propagation;
- OpenTelemetry tracing;
- trace propagation через Kafka headers.

Зачем: расследование проблем в event-driven системе без correlation ID сильно усложняется.

### Grafana dashboards

После MVP подготовить dashboards:

- Gateway latency/throughput/error rate;
- Router throughput/retry/DLQ;
- Kafka lag по consumer groups;
- Redis availability и latency;
- PostgreSQL latency и connection pool;
- JVM heap/gc/thread metrics.

## P2. Audit API

### Полноценная история попыток

В MVP таблица `audit.event_processing_attempt` подготовлена, но история попыток еще не заполняется полноценно.

После MVP:

- писать отдельную attempt-запись для `ROUTING`, `ROUTED`, `RETRY_SCHEDULED`, `DLQ`, `FAILED`;
- хранить duration, error code, error message, topic, partition, offset;
- показывать attempts в REST API.

Зачем: audit должен объяснять не только последний статус, но и весь путь события.

### API просмотра DLQ

После MVP:

- фильтр событий со статусом `DLQ`;
- просмотр ошибки;
- просмотр payload;
- replay action;
- ограничение доступа через Spring Security.

Зачем: DLQ без операционного API превращается в ручную работу через Kafka UI.

### Retention и archival

В MVP audit retention принят как 30 дней.

После MVP:

- job для очистки старых audit events;
- архивирование в S3/MinIO;
- разные retention policies по источникам;
- отдельная политика хранения payload с персональными данными.

## P2. Schema management

### Schema Registry или контрактная валидация

В MVP используется JSON + `schemaVersion`.

После MVP:

- JSON Schema для raw/normalized/audit/retry/DLQ envelopes;
- валидация входящих событий;
- backward/forward compatibility checks;
- опционально Avro/Protobuf + Schema Registry.

Зачем: при росте числа источников и consumers нужен управляемый evolution контрактов.

### Нормализаторы по sourceType

В MVP реализуется `GenericNormalizer`.

После MVP:

- `TelegramNormalizer`;
- позже — Jira/GitLab/CRM/VK без специальных костылей в core;
- registry нормализаторов по `sourceType`;
- тестовые fixtures для каждого sourceType.

Зачем: новый источник должен подключаться расширением нормализатора и конфигурации, а не переписыванием Router.

## P2. API и OpenAPI

### OpenAPI snapshots

В MVP OpenAPI генерируется из кода через springdoc.

После MVP:

- сохранять generated `openapi.json` в resources или `docs/openapi`;
- проверять diff OpenAPI в CI;
- добавить examples для Gateway и Audit API;
- документировать error responses.

### Spring Security для Audit API

После MVP:

- роли `ADMIN`, `OPERATOR`, `VIEWER`;
- read-only доступ к событиям;
- отдельное право на replay;
- audit изменений конфигурации.

## P2. Local/dev/prod infrastructure

### Kubernetes manifests

После MVP:

- Deployment/Service для каждого микросервиса;
- readiness/liveness probes;
- resource requests/limits;
- HPA;
- ConfigMap/Secret;
- graceful shutdown settings;
- PodDisruptionBudget.

### CI pipeline

После MVP:

- build/test для каждого Maven-проекта;
- Docker image build;
- Testcontainers integration tests;
- static checks;
- OpenAPI diff;
- basic security scan.

### Docker images для сервисов

После MVP:

- Dockerfile для каждого сервиса;
- non-root user;
- layered jar;
- healthcheck;
- version labels.

## P3. Performance и load testing

### Нагрузочные сценарии

После MVP:

- steady load;
- burst load;
- duplicate storm;
- Redis unavailable;
- Kafka slow/unavailable;
- Audit API lag;
- Router DLQ spike.

Инструменты:

- k6 или Gatling для HTTP Gateway;
- kafka-producer-perf-test для Kafka;
- Prometheus/Grafana для анализа.

### Оптимизация Kafka partitioning

После MVP:

- проверить распределение ключей `sourceKey + externalEventId` и business partition key;
- избежать hot partitions;
- сравнить partition count 12/24/48;
- измерить consumer lag при разном числе Router instances.

### Backpressure

После MVP:

- ограничение ingress в Gateway;
- graceful 429/503;
- Kafka producer buffer metrics;
- circuit breaker для degraded dependencies;
- отдельные лимиты для source groups.

## P3. Developer experience

### End-to-end local scenario

После MVP:

- script для запуска infra;
- script для seed/update configs;
- curl examples для generic и Telegram;
- проверка сообщений в Kafka UI;
- проверка audit events через REST.

### Contract fixtures

После MVP:

- `fixtures/generic/*.json`;
- `fixtures/telegram/*.json`;
- negative fixtures;
- replay fixtures.

## Что не делать до MVP

Чтобы не раздуть учебный проект раньше времени, до завершения MVP не стоит внедрять:

- полноценный Vault;
- Schema Registry;
- Kafka transactions;
- Kubernetes manifests;
- HPA;
- сложный UI для Audit API;
- поддержку большого количества источников;
- оптимизацию partition count без нагрузочных тестов.

Эти вещи нужны, но их ценность появляется после работающего end-to-end потока и первых измерений.
