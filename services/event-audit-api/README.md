# Event Audit API

Хранит аудит обработки событий, конфигурацию источников и правила маршрутизации.

Локальный порт: `8082`.

Health:

```text
GET http://localhost:8082/actuator/health
```

Configuration API:

```text
GET http://localhost:8082/api/v1/sources
GET http://localhost:8082/api/v1/sources/{id}
GET http://localhost:8082/api/v1/routes
GET http://localhost:8082/api/v1/routes/{id}
```

Events API:

```text
GET http://localhost:8082/api/v1/events
GET http://localhost:8082/api/v1/events/{id}
GET http://localhost:8082/api/v1/events?source=generic-dev&status=ACCEPTED
GET http://localhost:8082/api/v1/events?externalEventId=evt-123
GET http://localhost:8082/api/v1/events?correlationId=demo-correlation-id
POST http://localhost:8082/api/v1/events/{id}/replay
```

Liquibase создает schema `audit`, таблицы конфигурации и seed data для `generic-dev` и `telegram-prod`.

Audit events:

- читает `audit.events.v1`;
- сохраняет/обновляет `audit.event`;
- поддерживает статусы `ACCEPTED`, `ROUTING`, `ROUTED`, `RETRY_SCHEDULED`, `DLQ`, `REPLAY_REQUESTED`, `REPLAYED`.

Replay:

- endpoint `POST /api/v1/events/{id}/replay`;
- payload берется из PostgreSQL `audit.event.payload`;
- публикует replay command в `replay.commands.v1`;
- обновляет статус события на `REPLAY_REQUESTED`.

Config publishing:

- при старте сервис читает `audit.webhook_source` и публикует snapshot в `platform.source-config.v1`;
- при старте сервис читает `audit.routing_rule` и публикует snapshot в `platform.route-config.v1`;
- оба topic являются compacted topics.
