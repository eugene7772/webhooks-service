# Сценарий прохождения события

## 1. Основной happy path

1. Внешняя система отправляет webhook.
2. Ingress направляет запрос в один из экземпляров Webhook Gateway.
3. Gateway генерирует или принимает `correlationId`.
4. Gateway находит конфигурацию источника в локальном кэше.
5. Gateway проверяет API key, JWT или HMAC-подпись.
6. Gateway применяет rate limit.
7. Gateway проверяет размер и обязательные поля запроса.
8. Gateway извлекает `externalEventId`.
9. Gateway выполняет Redis-команду:

   ```text
   SET dedup:{source}:{externalEventId} token NX EX ttl
   ```

10. Если ключ уже существует, Gateway возвращает идемпотентный `202 Accepted`.
11. Если событие новое, Gateway публикует его в Kafka:
    - `acks=all`;
    - `enable.idempotence=true`;
    - `min.insync.replicas >= 2`.
12. После Kafka acknowledgment Gateway публикует audit event со статусом `ACCEPTED` в `audit.events.v1`.
13. Только после успешной публикации raw event Gateway возвращает `202 Accepted`.
14. Event Router получает событие и начинает Kafka transaction.
15. Router нормализует payload и выбирает маршрут.
16. Нормализованное событие и audit status публикуются в рамках Kafka transaction.
17. Offset исходного события фиксируется в той же транзакции.
18. При временной ошибке событие транзакционно перемещается в retry topic.
19. При постоянной ошибке или исчерпании попыток событие помещается в DLQ.
20. Event Audit API получает status events и обновляет PostgreSQL.
21. При replay Event Audit API записывает команду в outbox.
22. Outbox publisher отправляет команду в `replay.commands.v1`.

## 2. Сценарии сбоя Gateway

- Сбой до публикации Kafka: `202` не возвращен, источник должен повторить запрос.
- Сбой после публикации, но до HTTP-ответа: источник может повторить запрос; Redis или downstream-идемпотентность устранят дубликат.
- Kafka недоступна: Gateway возвращает `503`, но не `202`.
- Redis недоступен: политика должна быть конфигурируемой. Для надежности предпочтительнее продолжить публикацию в Kafka, полагаясь на downstream-идемпотентность, чем потерять событие.

Redis является оптимизацией, а не единственным механизмом надежности.
