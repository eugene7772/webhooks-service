package ru.highload.audit.infrastructure.kafka.audit;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEventMessage(
        UUID eventId,
        String sourceKey,
        String externalEventId,
        String status,
        Instant occurredAt,
        String correlationId,
        String payload,
        Map<String, String> metadata,
        int schemaVersion
) {
}
