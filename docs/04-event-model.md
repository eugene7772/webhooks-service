# Единая модель события

## 1. Пример контракта

```json
{
  "eventId": "01900000-0000-7000-8000-000000000001",
  "source": "gitlab",
  "externalEventId": "external-123",
  "eventType": "merge_request.updated",
  "occurredAt": "2026-06-25T10:00:00Z",
  "receivedAt": "2026-06-25T10:00:01Z",
  "correlationId": "01900000-0000-7000-8000-000000000002",
  "payload": {},
  "metadata": {
    "sourceKey": "gitlab-production",
    "contentType": "application/json"
  },
  "schemaVersion": 1
}
```

## 2. Поля

- `eventId` — внутренний глобально уникальный идентификатор.
- `source` — тип внешней системы.
- `externalEventId` — идентификатор события во внешней системе.
- `eventType` — нормализованный тип события.
- `occurredAt` — время возникновения события у источника.
- `receivedAt` — время приема события Gateway.
- `correlationId` — идентификатор трассировки.
- `payload` — нормализованные бизнес-данные.
- `metadata` — технические и дополнительные данные.
- `schemaVersion` — версия контракта.

## 3. Требования к совместимости

- Новые версии схем должны быть обратно совместимыми для существующих consumers.
- Удаление или переименование полей выполняется только через новую major-версию topic или контракта.
- Для MVP используется JSON и обязательный `schemaVersion`.
- После MVP можно добавить Avro или Protobuf и Schema Registry.
