# DDD и доменная модель

## 1. Подход

В проекте используется pragmatic DDD: применяем DDD там, где он помогает держать границы, правила и язык предметной области, но не усложняем MVP event sourcing, CQRS или избыточными абстракциями.

Основная цель DDD в этом проекте:

- явно разделить ответственность микросервисов;
- не смешивать прием webhook, маршрутизацию и аудит;
- описать единый язык предметной области;
- защитить важные бизнес-правила;
- избежать прямого доступа сервисов к чужим данным.

## 2. Bounded Contexts

| Bounded Context | Сервис | Ответственность |
|---|---|---|
| Webhook Intake | Webhook Gateway | Прием webhook, аутентификация, rate limiting, первичная дедупликация, публикация raw event |
| Event Routing | Event Router | Нормализация, классификация, выбор маршрута, retry, DLQ, идемпотентная обработка |
| Event Audit & Configuration | Event Audit API | Аудит обработки, история попыток, конфигурация источников, правила маршрутизации, replay |

Каждый bounded context имеет собственную модель и не использует напрямую таблицы другого сервиса.

## 3. Ubiquitous Language

| Термин | Значение |
|---|---|
| Webhook Source | Внешняя система или конкретная интеграция, отправляющая webhook |
| Source Key | Уникальный ключ источника в URL и конфигурации |
| External Event ID | Идентификатор события во внешней системе |
| Raw Webhook Event | Исходное событие, принятое Gateway без нормализации |
| Normalized Event | Событие, приведенное Router к единой внутренней модели |
| Event Type | Нормализованный тип события |
| Route | Правило доставки события в целевой Kafka topic |
| Processing Attempt | Одна попытка обработки события |
| Retry | Повторная обработка после временной ошибки |
| DLQ Event | Событие, которое не удалось обработать после исчерпания retry или из-за постоянной ошибки |
| Replay | Повторный запуск обработки события из Audit API |
| Correlation ID | Идентификатор трассировки запроса и связанных событий |
| Deduplication Key | Ключ дедупликации `sourceKey + externalEventId` |
| Schema Version | Версия контракта события |

## 4. Aggregates

### 4.1. Event Audit & Configuration context

Главный aggregate:

```text
WebhookEvent
```

Отвечает за:

- текущий статус события;
- количество попыток обработки;
- последнюю ошибку;
- связь с source и external event id;
- допустимые переходы статусов.

Правила:

- нельзя создать два события с одинаковыми `sourceId + externalEventId`;
- попытка обработки увеличивает `attemptCount`;
- DLQ-статус устанавливается только после постоянной ошибки или исчерпания retry;
- replay разрешен только для статусов, допускающих повторную обработку.

Дополнительные aggregates:

```text
WebhookSource
RoutingRule
ReplayRequest
```

`WebhookSource` отвечает за:

- включен источник или нет;
- тип аутентификации;
- ссылку на секрет;
- лимиты;
- способ извлечения `externalEventId`.

`RoutingRule` отвечает за:

- соответствие source и event type;
- целевой topic;
- приоритет;
- включение/отключение правила.

`ReplayRequest` отвечает за:

- идемпотентность replay-команды;
- связь с исходным событием;
- статус публикации replay-команды.

### 4.2. Webhook Intake context

Gateway не должен иметь тяжелую доменную модель. Его доменная область — admission control.

Основные concepts:

```text
WebhookRequest
AuthenticationResult
RateLimitDecision
DeduplicationDecision
RawWebhookEvent
```

Большинство этих объектов являются value objects или результатами domain/application services, а не aggregates.

### 4.3. Event Routing context

Router в основном реализует pipeline обработки.

Основные concepts:

```text
RawWebhookEvent
NormalizedEvent
RouteDecision
ProcessingResult
RetryDecision
```

Ключевые domain services:

- `Normalizer`;
- `RouteResolver`;
- `RetryPolicy`;
- `ErrorClassifier`;
- `IdempotencyChecker`.

## 5. Value Objects

Value objects нужны, чтобы не передавать критичные идентификаторы и ключи как произвольные строки.

Рекомендуемые value objects:

- `EventId`;
- `SourceKey`;
- `ExternalEventId`;
- `CorrelationId`;
- `EventType`;
- `SchemaVersion`;
- `KafkaTopicName`;
- `DeduplicationKey`;
- `PayloadSize`;
- `RetryAttempt`.

Рекомендуемые enums:

- `AuthType`;
- `ProcessingStatus`;
- `ErrorType`;
- `RetryLevel`;

## 6. Domain Events и Integration Events

В проекте важно различать domain events и integration events.

Domain event — событие внутри bounded context. Например:

```text
WebhookEventAccepted
WebhookEventRouted
WebhookEventMovedToDlq
SourceConfigurationChanged
ReplayRequested
```

Integration event — контракт между сервисами через Kafka. Например:

```text
RawWebhookReceived
NormalizedEventProduced
AuditStatusChanged
SourceConfigChanged
RouteConfigChanged
ReplayCommandCreated
```

Для MVP не требуется строить сложный механизм domain events внутри кода. Достаточно явно описать Kafka integration events как публичные контракты.

## 7. Application Services и Use Cases

Controllers и Kafka listeners не должны содержать бизнес-логику. Они должны вызывать application services.

### 7.1. Gateway

Основной use case:

```text
AcceptWebhookUseCase
```

Шаги:

1. принять HTTP-запрос;
2. определить источник;
3. проверить аутентификацию;
4. проверить лимиты;
5. выполнить дедупликацию;
6. сформировать raw event envelope;
7. опубликовать в Kafka;
8. вернуть результат приема.

### 7.2. Router

Основной use case:

```text
RouteWebhookEventUseCase
```

Шаги:

1. принять raw event из Kafka;
2. проверить идемпотентность;
3. нормализовать payload;
4. определить event type;
5. выбрать route;
6. классифицировать ошибку при сбое;
7. опубликовать target event, retry или DLQ;
8. опубликовать audit event;
9. зафиксировать offset.

### 7.3. Audit API

Основные use cases:

```text
SearchEventsUseCase
GetEventDetailsUseCase
HandleAuditEventUseCase
CreateSourceUseCase
UpdateSourceUseCase
CreateRoutingRuleUseCase
UpdateRoutingRuleUseCase
ReplayEventUseCase
PublishOutboxEventsUseCase
```

## 8. Рекомендуемая внутренняя структура сервисов

Для каждого микросервиса используется упрощенная hexagonal architecture.

```text
src/main/java/ru/highload/{service}/
├── domain/
│   ├── model/
│   ├── value/
│   └── service/
├── application/
│   ├── port/
│   │   ├── in/
│   │   └── out/
│   └── usecase/
├── infrastructure/
│   ├── kafka/
│   ├── persistence/
│   ├── redis/
│   └── config/
└── api/
    ├── rest/
    └── dto/
```

Правило: если сервис маленький, структура может быть проще. Не нужно создавать пустые пакеты заранее.

## 9. Repositories

Repository используется только там, где сервис владеет persistent state.

В MVP основные repositories находятся в Event Audit API:

- `WebhookSourceRepository`;
- `RoutingRuleRepository`;
- `WebhookEventRepository`;
- `ProcessingAttemptRepository`;
- `OutboxEventRepository`.

Gateway и Router не должны иметь repositories к таблицам `audit`.

Если Gateway или Router позже получат собственные таблицы в схемах `gateway` или `router`, repositories создаются только внутри соответствующего сервиса.

## 10. DTO, domain model и Kafka contracts

Нельзя смешивать:

- REST DTO;
- Kafka DTO;
- JPA entities;
- domain model.

Для MVP допускается простое маппирование вручную. Автоматические mapper-фреймворки можно добавить позже, если маппинга станет много.

Правила:

- REST DTO живут в `api/dto`;
- Kafka contracts живут в `infrastructure/kafka` или отдельном package `contract`;
- JPA entities живут в `infrastructure/persistence`;
- domain model не зависит от Spring, Kafka, JPA и Redis.

## 11. Что обязательно для MVP

- Зафиксировать bounded contexts.
- Использовать общий словарь терминов.
- Соблюдать владение данными.
- Использовать use cases вместо толстых controllers/listeners.
- Не давать сервисам читать чужие таблицы.
- Выделить value objects для ключевых ID и ключей.
- Разделять REST DTO, Kafka DTO, JPA entities и domain model.
- Описать integration events как публичные контракты.
- Реализовать базовые правила перехода статусов события в Audit API.

## 12. Что не нужно делать в MVP

- Event sourcing.
- CQRS.
- Сложный механизм domain events внутри каждого сервиса.
- Shared domain library.
- Generic repository.
- Абстрактные фабрики без необходимости.
- Глубокая иерархия aggregates.
- Избыточная clean architecture с десятками пустых классов.
