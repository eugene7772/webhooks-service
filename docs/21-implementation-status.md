# Implementation status

Текущий статус реализации по исходной дорожной карте.

| Этап | Статус | Что реализовано | Что осталось |
|---|---:|---|---|
| 0. Подготовка репозитория | Готово | 3 Maven/Spring Boot сервиса, Docker Compose infra, Java 21, Actuator | Ничего критичного |
| 1. Audit API как владелец конфигурации | Готово | Liquibase schema `audit`, `webhook_source`, `routing_rule`, seed для generic/Telegram, REST read API | CRUD конфигурации после MVP |
| 2. Распространение конфигурации | Готово | `platform.source-config.v1`, `platform.route-config.v1`, config caches, readiness | Строгий end-offset snapshot после MVP |
| 3. Gateway happy path generic | Готово | Endpoint `/api/v1/webhooks/{sourceKey}`, auth, Redis dedup, raw publish, `ACCEPTED` audit | Rate limiting после MVP |
| 4. Audit API принимает audit events | Готово | Consumer `audit.events.v1`, `audit.event`, event search API | Полная история attempts после MVP |
| 5. Router happy path | Готово | Generic/Telegram normalizers, route lookup, target publish, `ROUTING/ROUTED` audit | Дополнительные normalizers после MVP |
| 6. Retry и DLQ | Готово | Retry topics, DLQ, error classification, `RETRY_SCHEDULED`, `DLQ` | Неблокирующий delay retry после MVP |
| 7. Telegram | Готово | `telegram-prod`, custom header auth, `TelegramNormalizer`, `tg_updates-dev1` | Больше Telegram update types после MVP |
| 8. Kafka transactions | Готово | Router transactional listener container, `KafkaTransactionManager`, `read_committed` | Интеграционный crash-test после MVP |
| 9. Replay | Готово | `POST /api/v1/events/{id}/replay`, `replay.commands.v1`, Router replay consumer, `REPLAY_REQUESTED/REPLAYED` | Idempotency-Key и replay limits после MVP |
| 10. Observability и нагрузка | Готово для MVP | Micrometer metrics, Prometheus, Grafana, k6 smoke/baseline/spike/duplicate scripts, demo guide | kafka-exporter, full alerting, long soak tests после MVP |

## Что уже выходит за минимальный MVP

Дополнительно реализованы:

- Dockerfile для каждого сервиса;
- Kubernetes manifests;
- HPA/PDB для Gateway и Router;
- Grafana provisioning;
- Post-MVP backlog.

## Главные MVP-компромиссы

1. Redis dedup работает fail-open.
2. Retry delay в Router блокирует consumer thread до `notBefore`.
3. Audit API пока не имеет полноценного CRUD конфигурации.
4. Replay пока без `Idempotency-Key`.
5. Попытки обработки не пишутся в `event_processing_attempt` полноценно.
6. Нет Schema Registry; используется JSON + `schemaVersion`.
7. Нет HMAC/JWT auth modes, кроме архитектурной заготовки.

Эти компромиссы зафиксированы в [Post-MVP backlog](18-post-mvp-backlog.md).
