# План нагрузочного тестирования

Основной инструмент для HTTP-нагрузки — k6. Для контроля доставки используется отдельный Kafka consumer.

## 1. Baseline

```text
500 RPS
10 минут
```

Цель: определить базовые latency и потребление ресурсов.

## 2. Целевая нагрузка

```text
2 000 RPS
30 минут
```

Цель: проверить устойчивую работу без роста consumer lag и ошибок.

## 3. Spike

```text
2 000 RPS -> 10 000 RPS -> 2 000 RPS
пик длится 60 секунд
```

Цель: проверить обработку резкого пика, rate limiting и восстановление очередей.

## 4. Duplicate storm

```text
50% запросов имеют одинаковый externalEventId
```

Цель: проверить Redis-дедупликацию, PostgreSQL unique constraint и нагрузку от повторов.

## 5. Kafka slowdown

- искусственно увеличить broker latency;
- остановить один broker;
- проверить поведение при недостаточном ISR;
- проверить отсутствие подтвержденных, но потерянных событий.

## 6. Router slowdown

- добавить задержку нормализации;
- наблюдать consumer lag;
- проверить восстановление после снятия нагрузки;
- определить необходимое число Router replicas.

## 7. Poison message

- отправить некорректный payload;
- проверить классификацию ошибки;
- проверить retry и DLQ;
- убедиться, что одна partition не блокируется навсегда.

## 8. Pod termination

- удалить Gateway и Router pods под нагрузкой;
- проверить graceful shutdown;
- проверить повторную доставку;
- проверить отсутствие потери подтвержденных событий.

## 9. Контролируемые метрики

- HTTP RPS;
- p50, p95 и p99 latency;
- количество `202`, `429`, `4xx`, `5xx`;
- Kafka produce latency;
- Kafka consumer lag;
- records processed per second;
- retry rate;
- DLQ size;
- Redis latency и dedup hit ratio;
- PostgreSQL transaction latency;
- JVM heap;
- GC pause;
- CPU;
- количество принятых HTTP-событий;
- количество событий в целевых topics и DLQ.

Основной критерий надежности:

```text
Количество уникальных событий с HTTP 202
=
Количество уникальных событий в target topics
+
Количество уникальных событий в DLQ
```

## 10. Smoke scripts

Generic:

```bash
k6 run tests/load/generic-webhook-smoke.js
```

Telegram:

```bash
k6 run -e TELEGRAM_PROD_WEBHOOK_SECRET=$TELEGRAM_PROD_WEBHOOK_SECRET tests/load/telegram-webhook-smoke.js
```

## 11. Baseline, spike и duplicate storm scripts

Generic baseline:

```bash
k6 run -e GENERIC_DEV_API_KEY=$GENERIC_DEV_API_KEY -e RATE=100 -e DURATION=5m tests/load/generic-baseline.js
```

Generic spike:

```bash
k6 run -e GENERIC_DEV_API_KEY=$GENERIC_DEV_API_KEY -e BASE_RATE=200 -e SPIKE_RATE=1000 tests/load/generic-spike.js
```

Generic duplicate storm:

```bash
k6 run -e GENERIC_DEV_API_KEY=$GENERIC_DEV_API_KEY -e RATE=100 -e DUPLICATE_RATIO=0.5 tests/load/generic-duplicate-storm.js
```

Telegram baseline:

```bash
k6 run -e TELEGRAM_PROD_WEBHOOK_SECRET=$TELEGRAM_PROD_WEBHOOK_SECRET -e RATE=50 -e DURATION=5m tests/load/telegram-baseline.js
```

Параметры можно менять через environment variables:

- `GATEWAY_URL`;
- `RATE`;
- `DURATION`;
- `PREALLOCATED_VUS`;
- `MAX_VUS`;
- `BASE_RATE`;
- `SPIKE_RATE`;
- `DUPLICATE_RATIO`;
- `DUPLICATE_POOL_SIZE`.
