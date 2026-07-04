# Event Router

Читает raw webhook events из Kafka, нормализует payload, выбирает маршрут и публикует события в target topics.

Локальный порт: `8081`.

Публичного бизнес REST API нет. Порт используется для actuator endpoints.

Health:

```text
GET http://localhost:8081/actuator/health
```

Configuration:

- читает routing rules из Kafka topic `platform.route-config.v1`;
- хранит routing rules в локальном in-memory cache;
- readiness остается `DOWN`, пока route config cache не получил конфигурацию.

Routing happy path:

- читает raw events из `raw.webhooks.v1`;
- поддерживает `GenericNormalizer` для `sourceType=GENERIC`;
- поддерживает `TelegramNormalizer` для `sourceType=TELEGRAM`;
- публикует `ROUTING` и `ROUTED` audit events в `audit.events.v1`;
- публикует normalized event в target topic из routing rule, например `generic_events-dev1`;
- использует Kafka transaction: target/audit/retry/DLQ публикации и commit offset выполняются в одной transaction boundary.

Telegram routing:

- `sourceKey=telegram-prod`;
- `sourceType=TELEGRAM`;
- `eventType=telegram.update`;
- target topic из seed-конфигурации: `tg_updates-dev1`;
- partition key для обычных сообщений: `telegram-prod:{message.chat.id}`.

Retry/DLQ:

- временные ошибки, например недоступность Kafka при публикации, классифицируются как retryable;
- постоянные ошибки, например неподдержанный `sourceType`, невалидный payload или отсутствие route rule, отправляются в DLQ;
- retry-сообщения публикуются в `router.retry.1m.v1`, `router.retry.5m.v1`, `router.retry.30m.v1`;
- после исчерпания `app.router.max-attempts` событие публикуется в `router.dlq.v1`;
- для retry публикуется audit status `RETRY_SCHEDULED`;
- для DLQ публикуется audit status `DLQ`;
- исходный Kafka offset попадает в Kafka transaction только после успешной публикации события в target topic, retry topic или DLQ.

Kafka transactions:

- producer использует `transaction-id-prefix`;
- listener container использует `KafkaTransactionManager`;
- consumer настроен на `isolation.level=read_committed`;
- manual ack в listeners не используется: offset фиксирует transactional container при успешном завершении listener method.

Replay:

- читает replay commands из `replay.commands.v1`;
- восстанавливает `RawWebhookEvent` из command payload;
- публикует событие обратно в `raw.webhooks.v1`;
- публикует audit status `REPLAYED`;
- replay publish и commit offset replay command выполняются в Kafka transaction.

MVP-компромисс по задержке retry:

- retry envelope содержит `notBefore`;
- retry listener дожидается `notBefore` перед повторной обработкой;
- это простая и надежная для учебного MVP схема, но при больших задержках и высоком трафике лучше заменить ее на production-механику без блокировки consumer thread.
