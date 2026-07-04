# Kafka topics, retry, DLQ и партиционирование

## 1. Topics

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

## 1.1. Кто задает целевой topic

Целевой topic задается в конфигурации маршрутизации:

```text
audit.routing_rule.target_topic
```

Пример:

```text
tg_updates-dev1
```

Это означает:

- Webhook Platform принимает Telegram webhook;
- Router нормализует событие;
- Router публикует результат в topic `tg_updates-dev1`;
- целевой бизнес-сервис сам состоит в consumer group и обрабатывает события из `tg_updates-dev1` по своей бизнес-логике.

Платформа не должна знать внутреннюю бизнес-логику целевого сервиса.

Физическое создание Kafka topic должно быть управляемым:

- для локального MVP — вручную или через Docker Compose infra/init script;
- для production — через IaC/Helm/Terraform/GitOps или Kafka admin process.

Приложения не должны неявно создавать production topics при первом publish.

Начальный набор topics для MVP:

```text
raw.webhooks.v1
audit.events.v1
replay.commands.v1
platform.source-config.v1
platform.route-config.v1
router.dlq.v1
router.retry.1m.v1
router.retry.5m.v1
router.retry.30m.v1
generic_events-dev1
tg_updates-dev1
```

Target topics для бизнес-сервисов создаются инфраструктурно. Audit API на первом этапе не валидирует существование topic при сохранении routing rule. Позже можно добавить валидацию через Kafka Admin API.

## 2. Ключ `raw.webhooks.v1`

```text
sourceKey:externalEventId
```

Преимущества:

- одинаковый webhook попадает в одну partition;
- сохраняется порядок повторных доставок одного события;
- при случайных external ID нагрузка распределяется равномерно.

## 3. Ключ целевых topics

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

## 4. Надежная публикация Gateway

Для producer Gateway:

```text
acks=all
enable.idempotence=true
retries > 0
delivery.timeout.ms настроен явно
request.timeout.ms настроен явно
```

Для broker/topic:

```text
replication.factor >= 3
min.insync.replicas >= 2
unclean.leader.election.enable=false
```

Для локального MVP в Docker Compose допустим один broker, но в документации и production-профиле должны быть указаны надежные настройки.

## 5. Event Router transactions

Router должен публиковать результат обработки и фиксировать offset исходного сообщения в одной Kafka transaction.

Consumers целевых topics должны использовать:

```text
isolation.level=read_committed
```

Это снижает риск дубликатов на границе consume-transform-produce.

В текущей реализации Router:

- producer использует `transaction-id-prefix`;
- listener container настроен через `KafkaTransactionManager`;
- `target topic`, `audit.events.v1`, retry topics, DLQ и offset исходного сообщения фиксируются в одной Kafka transaction;
- consumer использует `isolation.level=read_committed`;
- manual ack в raw/retry listeners не используется.

Transaction boundary:

```text
poll raw/retry record
-> normalize/route
-> publish target event или retry/DLQ event
-> publish audit event
-> send consumed offset to transaction
-> commit Kafka transaction
```

Если публикация результата или audit event падает, transaction откатывается, offset не фиксируется, и Kafka сможет доставить исходное событие повторно.

Ограничение: Kafka transactions снижают риск дублей между consume и produce, но не отменяют требование идемпотентности downstream consumers. Consumer целевого бизнес-сервиса все равно должен быть готов к повторной доставке.

## 6. Retry и DLQ

Классификация ошибок:

- transient — временная ошибка, например timeout внешней зависимости или временная ошибка БД;
- permanent — некорректный payload, неизвестный source, невозможная нормализация.

Рекомендуемый маршрут:

```text
raw.webhooks.v1
-> router.retry.1m.v1
-> router.retry.5m.v1
-> router.retry.30m.v1
-> router.dlq.v1
```

DLQ-сообщение должно содержать:

- исходный payload;
- source;
- externalEventId;
- correlationId;
- original topic;
- original partition;
- original offset;
- retry count;
- error type;
- error message;
- timestamp последней ошибки.
