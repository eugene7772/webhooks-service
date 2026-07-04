# Документация проекта

Проект: **Платформа приема и маршрутизации webhook-событий**.

## Разделы

1. [Функциональные и нефункциональные требования](01-requirements.md)
2. [Архитектура и схема компонентов](02-architecture.md)
3. [Сценарий прохождения события](03-event-flow.md)
4. [Единая модель события](04-event-model.md)
5. [Kafka topics, retry, DLQ и партиционирование](05-kafka.md)
6. [Модель данных PostgreSQL и Redis](06-storage.md)
7. [API-контракты](07-api.md)
8. [Структура Maven-проектов](08-project-structure.md)
9. [План реализации MVP](09-mvp-plan.md)
10. [План нагрузочного тестирования](10-load-testing.md)
11. [Observability: Prometheus и Grafana](11-observability.md)
12. [Проблемы и архитектурные компромиссы](12-tradeoffs.md)
13. [Открытые вопросы перед реализацией](13-open-questions.md)
14. [DDD и доменная модель](14-domain-model.md)
15. [Подключение нового источника](15-source-onboarding.md)
16. [Статусы обработки события](16-event-statuses.md)
17. [Локальные соглашения MVP](17-local-mvp-conventions.md)
18. [Post-MVP backlog](18-post-mvp-backlog.md)
19. [Kubernetes deployment MVP](19-kubernetes-deployment.md)
20. [Demo scenario](20-demo-scenario.md)
21. [Implementation status](21-implementation-status.md)

## Ключевая гарантия

Webhook Gateway возвращает `202 Accepted` только после подтверждения записи события Kafka-брокерами, но не ожидает нормализации, маршрутизации и аудита.

## Основные архитектурные решения MVP

1. Gateway подтверждает запрос только после Kafka `acks=all`.
2. Redis ускоряет дедупликацию, но не является единственным источником истины.
3. PostgreSQL unique constraint обеспечивает долговременную дедупликацию.
4. Event Router использует Kafka transactions и `read_committed`.
5. Retry реализуется фиксированными retry topics.
6. Конфигурация распространяется через compacted Kafka topics.
7. Event Audit API использует transactional outbox для команд и конфигурационных событий.
8. JSON и `schemaVersion` используются до внедрения Schema Registry.
9. Все сервисы stateless и масштабируются горизонтально.
10. Сложные оптимизации добавляются только после измерения реальных узких мест.

## Зафиксированные технические решения

- Реализуется 3 независимых микросервиса:
  - Webhook Gateway;
  - Event Router;
  - Event Audit API.
- Каждый микросервис является отдельным Maven-проектом со своим `pom.xml`.
- Общего parent multi-module Maven-проекта для сервисов в MVP не используется.
- Язык и фреймворк: Java 21, Spring Boot 3, Spring Web, Spring Kafka.
- Версия Spring Boot: `3.5.7`, одинаковая во всех `pom.xml`.
- Base packages:
  - `ru.highload.gateway`;
  - `ru.highload.router`;
  - `ru.highload.audit`.
- Общий `docker-compose.yml` поднимает инфраструктуру для всех сервисов.
- Локально инфраструктура запускается через Docker Compose, а микросервисы запускаются из IDE или Maven.
- Для локальной разработки используется PostgreSQL:
  - URL: `jdbc:postgresql://localhost:5432/postgres`;
  - login: `postgres`;
  - password: `ghwnj4l5kjtbnw`.
- Для каждого сервиса в PostgreSQL создается отдельная схема.
- Общий parent pom не используется.
- Для каждого сервиса хранится собственный OpenAPI-файл `openapi.json` в resources.
- Конфигурация источников и правил маршрутизации с MVP хранится в PostgreSQL, в схеме `audit`.
- Gateway и Router не читают конфигурацию напрямую из PostgreSQL. Конфигурация распространяется из Audit API через Kafka compacted topics.
- При недоступности Redis Gateway работает в fail-open режиме: принимает события и публикует их в Kafka, но пишет degraded logs и метрики.
- Для источников без auth header, но с секретом внутри payload, используется `PAYLOAD_SECRET`.
- Целевой Kafka topic задается в `RoutingRule.targetTopic`. Бизнес-сервис сам подписывается на этот topic и обрабатывает события по своей логике.
- Первые поддерживаемые источники MVP: `generic` и Telegram.
- Spring Boot version: `3.5.7`.
- Kafka topics создаются вручную или infra/init-скриптом, не приложениями.
- Audit payload retention для MVP: 30 дней.
- `secretReference` хранит имя environment variable, например `TELEGRAM_PROD_WEBHOOK_SECRET`.
- OpenAPI генерируется из кода через springdoc; snapshot сохраняется позже.
- Router не имеет публичного REST API и не требует собственного OpenAPI-контракта.
- Gateway публикует `ACCEPTED` audit event после успешной публикации raw event.
- Maven `groupId`: `ru.highload`.
- Локальные порты: Gateway `8080`, Router `8081`, Audit API `8082`.
- Начальные source/routing configs для `generic` и Telegram создаются через Liquibase seed data.
- Тестовый `generic` payload имеет фиксированный формат для end-to-end проверок.
