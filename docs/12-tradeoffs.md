# Проблемы и архитектурные компромиссы

## Итоговые решения для MVP

| № | Компромисс | Решение MVP |
|---:|---|---|
| 1 | Redis и Kafka не атомарны | Redis best-effort, состояния `PROCESSING`/`PUBLISHED`, TTL |
| 2 | Быстрый ответ против надежности | Gateway ждет Kafka ack, но не ждет Router и Audit API |
| 3 | Retry против порядка | При retry строгий порядок событий не гарантируется |
| 4 | Audit API отстает от Kafka | Eventual consistency допустима |
| 5 | JSON против Avro/Protobuf | JSON envelope + обязательный `schemaVersion` |
| 6 | Большие payload | Лимит payload `1 MB`, позже claim-check pattern |
| 7 | Рост audit database | JSONB допустим для MVP, retention и partitioning позже |
| 8 | Горячие partitions | Raw key `sourceKey:externalEventId`, target key `sourceKey:aggregateId` |
| 9 | Manual offsets | Сначала happy path с manual ack, затем Kafka transactions как этап MVP reliability |
| 10 | Конфигурация источников | PostgreSQL schema `audit` + Kafka compacted topics |
| 11 | Redis недоступен | Fail-open с degraded logs и метриками |

## 1. Redis и Kafka не атомарны

Если сначала записать dedup key, а затем произойдет сбой Kafka, событие может временно оказаться заблокированным.

Решение MVP:

- сначала создавать короткоживущее состояние `PROCESSING`;
- публиковать событие в Kafka;
- после подтверждения менять состояние на `PUBLISHED`;
- удалять ключ при известной ошибке публикации;
- устанавливать TTL;
- сохранять downstream-идемпотентность как обязательную защиту.

TTL:

- `PROCESSING`: 1–5 минут;
- `PUBLISHED`: 24 часа или больше, в зависимости от ожидаемого окна повторной доставки webhook-провайдера.

## 2. Быстрый ответ и надежность

Ответ до Kafka acknowledgment уменьшает latency, но нарушает требование отсутствия потери подтвержденных событий.

Компромисс:

- ожидать только durable Kafka publish;
- не ожидать Event Router и Event Audit API.

## 3. Retry topics и порядок событий

Пока одно событие находится в retry, следующие события того же aggregate могут быть обработаны раньше.

Возможные решения:

- принять это ограничение для MVP;
- блокировать aggregate;
- использовать state store;
- выполнять retry внутри partition с уменьшением throughput.

Для MVP отсутствие строгого порядка при retry следует явно документировать.

Consumers должны быть готовы к out-of-order событиям, если конкретный тип события не имеет отдельной стратегии строгого порядка.

## 4. Event Audit API отстает от Kafka

Из-за асинхронной обработки сразу после `202` событие может еще не отображаться в поиске.

Это ожидаемая eventual consistency. Целевая задержка аудита должна составлять не более нескольких секунд при нормальной нагрузке.

## 5. JSON против Avro или Protobuf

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

## 6. Большие payload

Kafka плохо подходит для многомегабайтных сообщений.

Для MVP следует ограничить body до `1 MB`.

Для больших payload позднее можно применить claim-check pattern:

- payload сохраняется в S3 или MinIO;
- Kafka-сообщение содержит ссылку, размер и checksum.

## 7. Рост audit database

Полные payload и история попыток быстро увеличивают PostgreSQL.

Возможные оптимизации:

- партиционирование таблиц по времени;
- retention policy;
- архивирование payload;
- BRIN-индексы;
- object storage для старых payload.

В MVP это следует предусмотреть в модели, но не реализовывать до появления измеримой необходимости.

## 8. Горячие partitions

Если ключ партиционирования имеет низкую кардинальность, отдельная partition может стать узким местом.

Меры:

- использовать `externalEventId` для raw events;
- использовать достаточно распределенный `aggregateId`;
- контролировать распределение records по partitions;
- не увеличивать число partitions без оценки порядка и стоимости rebalance.

## 9. Ручное управление offsets

Простой manual acknowledgment не устраняет окно между публикацией результата и commit offset.

Для Event Router предпочтительны Kafka transactions:

- результат публикуется транзакционно;
- offset входного сообщения включается в ту же транзакцию;
- downstream consumers используют `isolation.level=read_committed`.

План MVP:

1. На первом end-to-end этапе допустим manual ack + идемпотентная обработка.
2. На этапе reliability Event Router переводится на Kafka transactions.
3. После включения transactions offset и результат обработки фиксируются атомарно в Kafka.
4. Consumers целевых topics используют `read_committed`.

## 10. Конфигурация источников

Обращение к PostgreSQL на каждый webhook ограничит throughput и создаст зависимость Gateway от базы.

Решение:

- Event Audit API хранит конфигурацию;
- изменения публикуются в compacted Kafka topic;
- Gateway и Router поддерживают локальный in-memory cache;
- после рестарта состояние восстанавливается чтением compacted topic.

Решение MVP:

- источник конфигурации — PostgreSQL в схеме `audit`;
- управляет конфигурацией только Event Audit API;
- Gateway и Router не ходят напрямую в PostgreSQL за конфигурацией;
- Gateway и Router получают конфигурацию через Kafka compacted topics;
- локальный `application.yml` не используется как основной источник конфигурации webhook sources.

Это решение немного усложняет MVP, но лучше соответствует highload-архитектуре: Gateway не делает database lookup на каждый входящий webhook, а конфигурация распространяется асинхронно и кэшируется локально.

## 11. Redis недоступен

Есть два поведения:

### Fail-closed

Gateway возвращает `503`, если Redis недоступен.

Плюсы:

- меньше риск принять дубликаты;
- проще объяснить дедупликацию;
- Redis остается обязательной частью admission control.

Минусы:

- Redis становится критической зависимостью приема webhook;
- при сбое Redis внешние системы начинают массово retry;
- доступность Gateway падает из-за временного сбоя кэша.

### Fail-open

Gateway продолжает принимать события без Redis-дедупликации и публикует их в Kafka.

Плюсы:

- выше доступность приема;
- меньше риск потерять событие из-за сбоя Redis;
- надежность доставки важнее идеальной фильтрации дублей.

Минусы:

- дубликатов может стать больше;
- нагрузка смещается на Kafka, Router и PostgreSQL unique constraints;
- downstream-идемпотентность становится обязательной.

Решение для MVP: использовать fail-open с явной метрикой и логированием degraded mode.

Причина: для webhook-платформы потеря или отказ приема события обычно хуже, чем повторная обработка. Дубликаты должны устраняться на нескольких уровнях: Redis, Kafka key, PostgreSQL unique constraint и идемпотентная обработка Router.

В fail-open режиме Gateway:

- пропускает Redis-дедупликацию;
- пропускает Redis-based rate limiting;
- публикует событие в Kafka;
- добавляет metadata о пропущенной дедупликации;
- увеличивает метрики degraded mode;
- пишет structured log с `correlationId`.
