# Структура Maven-проектов

В MVP используется не Maven multi-module, а 3 независимых Maven-проекта. У каждого микросервиса свой `pom.xml`, свои конфигурации, свои тесты и свой жизненный цикл сборки.

```text
webhooks-service/
├── services/
│   ├── webhook-gateway/
│   │   ├── pom.xml
│   │   ├── src/
│   │   └── README.md
│   ├── event-router/
│   │   ├── pom.xml
│   │   ├── src/
│   │   └── README.md
│   └── event-audit-api/
│       ├── pom.xml
│       ├── src/
│       └── README.md
├── libraries/
│   └── README.md
├── deploy/
│   ├── docker/
│   ├── compose/
│   │   └── docker-compose.yml
│   ├── kubernetes/
│   └── monitoring/
├── load-tests/
│   ├── k6/
│   └── datasets/
└── docs/
    ├── 00-index.md
    ├── 01-requirements.md
    ├── 02-architecture.md
    ├── 03-event-flow.md
    ├── 04-event-model.md
    ├── 05-kafka.md
    ├── 06-storage.md
    ├── 07-api.md
    ├── 08-project-structure.md
    ├── 09-mvp-plan.md
    ├── 10-load-testing.md
    ├── 11-observability.md
    └── 12-tradeoffs.md
```

## Правила независимости сервисов

- Каждый сервис можно собрать отдельно командой Maven из его директории.
- У каждого сервиса свой `application.yml`.
- У каждого сервиса свой набор Spring profiles.
- У каждого сервиса свой Liquibase changelog.
- У каждого сервиса своя PostgreSQL schema.
- Gateway и Audit API имеют OpenAPI-контракты.
- Router не имеет публичного REST API, кроме actuator endpoints, поэтому отдельный OpenAPI-контракт для него не требуется.
- Сервис не должен импортировать код напрямую из другого сервиса.
- Межсервисное взаимодействие идет через Kafka или HTTP API.
- Общий parent pom не используется.
- Локально сервисы запускаются из IDE или Maven.

## Общие библиотеки

На старте MVP лучше не создавать shared-библиотеки. Это снижает связность и упрощает понимание проекта.

Позже можно добавить отдельные publishable Maven-библиотеки, если появится реальное дублирование:

- event contracts;
- Kafka envelope;
- correlation ID support;
- observability support;
- test-support.

Даже если появятся общие библиотеки, они не должны превращаться в скрытый монолит с бизнес-логикой.

Для MVP события можно сериализовать в JSON с обязательным `schemaVersion`. Schema Registry и Avro или Protobuf следует добавить после реализации рабочего end-to-end сценария.

## Docker Compose

Один общий `docker-compose.yml` используется для инфраструктуры:

- PostgreSQL;
- Redis;
- Kafka;
- Kafka UI или Redpanda Console, опционально;
- Prometheus;
- Grafana.

Микросервисы можно запускать локально из IDE или Maven. Позже их можно добавить в Compose отдельными сервисами, но это не обязательно для первого MVP.

## Spring Boot version

Во всех сервисах используется:

```text
Spring Boot 3.5.7
```

## Maven coordinates

```text
groupId = ru.highload
```

Artifact IDs:

```text
webhook-gateway
event-router
event-audit-api
```

## Java packages

Base packages:

```text
Webhook Gateway  -> ru.highload.gateway
Event Router     -> ru.highload.router
Event Audit API  -> ru.highload.audit
```

Повторяющийся сегмент `webhooks` не используется, чтобы не раздувать package names.

## OpenAPI

OpenAPI генерируется из кода через springdoc.

Для MVP:

- Gateway: OpenAPI нужен;
- Audit API: OpenAPI нужен;
- Router: OpenAPI не нужен, так как публичного REST API нет.

Snapshot `openapi.json` можно сохранять позже как артефакт документации.

## Локальные порты

```text
Webhook Gateway  -> 8080
Event Router     -> 8081
Event Audit API  -> 8082
```

Router не имеет публичного бизнес REST API, но порт используется для actuator endpoints.
