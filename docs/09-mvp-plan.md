# План реализации MVP

## Этап 1. Инфраструктурный каркас

- Три независимых Maven-проекта:
  - `services/webhook-gateway`;
  - `services/event-router`;
  - `services/event-audit-api`.
- Docker Compose с Kafka, PostgreSQL и Redis.
- Единый локальный PostgreSQL:
  - `jdbc:postgresql://localhost:5432/postgres`;
  - `postgres`;
  - `ghwnj4l5kjtbnw`.
- Отдельные PostgreSQL schemas:
  - `gateway`;
  - `router`;
  - `audit`.
- Liquibase seed data для начальных конфигураций:
  - `generic`;
  - Telegram.
- Три Spring Boot приложения.
- Spring Boot `3.5.7` во всех `pom.xml`.
- Spring Boot Actuator.
- Readiness и liveness probes.
- Структурированные JSON-логи.
- Correlation ID.
- Testcontainers.
- OpenAPI через springdoc для Gateway и Audit API.
- Router без публичного OpenAPI.

## Этап 2. Gateway happy path

- Универсальный webhook endpoint.
- Поддержка тестового `generic` webhook payload.
- API key authentication.
- Ограничение размера body.
- Redis-дедупликация.
- Fail-open поведение при недоступном Redis.
- Публикация в `raw.webhooks.v1`.
- Публикация `ACCEPTED` audit event в `audit.events.v1` после успешной публикации raw event.
- Kafka acknowledgment перед `202`.
- Интеграционные тесты Redis и Kafka.

## Этап 3. Event Router

- Kafka consumer с ручным управлением offset.
- `GenericNormalizer`.
- Telegram normalizer.
- Единая модель события.
- Маршрутизация на основании конфигурации.
- На первом end-to-end этапе manual ack + идемпотентность.
- На этапе reliability — Kafka transactions.
- Публикация в целевые topics.
- Тесты повторной доставки и rebalance.

## Этап 4. Retry и DLQ

- Классификация ошибок на transient и permanent.
- Retry topics `1m`, `5m`, `30m`.
- DLQ.
- Сохранение original topic, partition, offset и error metadata.
- Тесты исчерпания retry.

## Этап 5. Event Audit API

- Liquibase migrations.
- Consumer `audit.events.v1`.
- Хранение событий и попыток.
- REST API поиска.
- Просмотр DLQ.
- Уникальное ограничение дедупликации.

## Этап 6. Конфигурация и replay

- CRUD источников и маршрутов в схеме `audit`.
- Transactional outbox.
- Compacted config topics.
- Replay commands.
- Версионирование конфигурации.

## Этап 7. Production readiness

- HMAC и JWT.
- Prometheus metrics.
- Grafana dashboards.
- Kubernetes manifests.
- Graceful shutdown.
- PodDisruptionBudget.
- Нагрузочные тесты.
- Fault-тесты.
- Проверка Kafka transactions и `read_committed` consumers.
