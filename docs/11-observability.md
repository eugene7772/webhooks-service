# Observability: Prometheus и Grafana

## 1. Цель

Observability нужна не только для демонстрации метрик, но и для проверки архитектурных требований:

- Gateway выдерживает входящий RPS;
- Kafka не теряет подтвержденные события;
- Router не накапливает неконтролируемый consumer lag;
- retry и DLQ видны операционно;
- Redis, PostgreSQL и Kafka не становятся скрытыми узкими местами.

## 2. Базовый стек

- Spring Boot Actuator.
- Micrometer.
- Prometheus registry.
- Endpoint `/actuator/prometheus`.
- Prometheus scrape config.
- Grafana dashboards.
- Structured JSON logs с `correlationId`.

## 3. Метрики Gateway

- `webhook_requests_total{source,status}` — количество входящих webhook-запросов.
- `webhook_request_duration_seconds{source}` — latency обработки HTTP-запроса.
- `webhook_payload_size_bytes{source}` — размер payload.
- `webhook_dedup_hits_total{source}` — количество найденных дублей.
- `webhook_rate_limited_total{source}` — количество запросов, отклоненных rate limiter.
- `webhook_auth_failures_total{source,auth_type}` — ошибки авторизации.
- `kafka_produce_duration_seconds{topic}` — latency публикации в Kafka.
- `kafka_produce_failures_total{topic,error}` — ошибки Kafka producer.

## 4. Метрики Event Router

- `router_events_processed_total{source,event_type,status}` — обработанные события.
- `router_processing_duration_seconds{source,event_type}` — время нормализации и маршрутизации.
- `router_retry_total{source,event_type,retry_level}` — количество retry.
- `router_dlq_total{source,event_type,error_type}` — события, отправленные в DLQ.
- `router_normalization_failures_total{source,error_type}` — ошибки нормализации.
- `kafka_consumer_lag{group,topic,partition}` — consumer lag.
- `kafka_consumer_records_total{group,topic}` — количество прочитанных сообщений.

## 5. Метрики Event Audit API

- `audit_events_saved_total{status}` — сохраненные статусы событий.
- `audit_event_save_duration_seconds` — latency записи в PostgreSQL.
- `audit_replay_requests_total{status}` — запросы на replay.
- `audit_outbox_pending_total` — количество неопубликованных outbox-событий.
- `audit_outbox_publish_failures_total` — ошибки публикации outbox.

## 6. Инфраструктурные метрики

- JVM heap usage.
- GC pauses.
- CPU usage.
- Memory usage.
- HTTP server requests.
- JDBC pool usage.
- Redis command latency.
- Kafka broker under-replicated partitions.
- Kafka broker request latency.
- PostgreSQL active connections.
- PostgreSQL transaction latency.

## 7. Grafana dashboards

Минимальные dashboards:

1. Gateway Overview:
   - RPS;
   - p95/p99 latency;
   - HTTP status distribution;
   - dedup hits;
   - rate limit hits;
   - Kafka produce latency.
2. Router Overview:
   - processed events per second;
   - processing latency;
   - retry rate;
   - DLQ rate;
   - consumer lag by topic and partition.
3. Audit API Overview:
   - save latency;
   - query latency;
   - outbox pending;
   - replay requests.
4. Infrastructure:
   - JVM;
   - Kafka;
   - PostgreSQL;
   - Redis.

## 8. Базовые alert rules

- Gateway p99 latency выше целевого значения 5 минут.
- Доля `5xx` выше 1% за 5 минут.
- Kafka producer errors больше 0.
- Consumer lag растет 10 минут подряд.
- DLQ получает события выше допустимого порога.
- Outbox pending растет 10 минут подряд.
- Redis latency выше порога.
- PostgreSQL connection pool близок к исчерпанию.
- Kafka under-replicated partitions больше 0.

Для MVP alerts можно описать в документации и добавить позже в `deploy/monitoring`.

## 9. Реализация Observability MVP

В MVP добавлены:

- Spring Boot Actuator endpoint `/actuator/prometheus` во всех сервисах;
- Prometheus в Docker Compose;
- Grafana в Docker Compose;
- Grafana datasource provisioning;
- базовый dashboard `Webhooks Service Overview`;
- прикладные Micrometer-метрики Gateway, Router и Audit API;
- MDC поля для логов: `correlationId`, `eventId`, `sourceKey`, `externalEventId`.

### Локальный запуск

Инфраструктура запускается командой:

```bash
docker compose --env-file .env.example -f deploy/compose/docker-compose.yml up -d
```

Микросервисы запускаются локально из IDE или Maven:

- Gateway: `localhost:8080`;
- Router: `localhost:8081`;
- Audit API: `localhost:8082`.

Prometheus внутри Docker обращается к локально запущенным сервисам через `host.docker.internal`.

UI:

- Prometheus: `http://localhost:9090`;
- Grafana: `http://localhost:3000`;
- Grafana credentials: `admin` / `admin`;
- Kafka UI: `http://localhost:8085`.

### Проверка Prometheus endpoint

```bash
curl http://localhost:8080/actuator/prometheus
curl http://localhost:8081/actuator/prometheus
curl http://localhost:8082/actuator/prometheus
```

### Smoke load test

Файл:

```text
tests/load/generic-webhook-smoke.js
```

Запуск:

```bash
k6 run tests/load/generic-webhook-smoke.js
```

Параметры:

```bash
k6 run -e GATEWAY_URL=http://localhost:8080 -e SOURCE_KEY=generic-dev tests/load/generic-webhook-smoke.js
```

### Прикладные метрики MVP

Gateway:

- `webhook_requests_total`;
- `webhook_accepted_total`;
- `webhook_duplicates_total`;
- `webhook_rejected_total`;
- `webhook_publish_failures_total`;
- `webhook_payload_size_bytes`;
- `webhook_request_duration_seconds`;
- `kafka_produce_duration_seconds`;
- `kafka_produce_failures_total`.

Router:

- `router_events_routed_total`;
- `router_retry_scheduled_total`;
- `router_dlq_total`;
- `router_normalization_failures_total`;
- `router_processing_duration_seconds`.

Audit API:

- `audit_events_saved_total`;
- `audit_event_save_failures_total`;
- `audit_event_save_duration_seconds`.
- `audit_replay_requests_total`.

Replay:

- `router_replay_commands_total`;
- `router_replayed_events_total`.

## 10. MVP-компромиссы

- JSON-логи через отдельный encoder пока не добавлены. MDC уже заполняется, но полноценный JSON logging оставлен post-MVP.
- Kafka consumer lag dashboard пока зависит от метрик, которые отдаст Spring Kafka/Micrometer. Если их будет недостаточно, после MVP нужно добавить kafka-exporter.
- Grafana dashboard минимальный: он нужен для быстрой проверки потока, а не для полноценной эксплуатации.
