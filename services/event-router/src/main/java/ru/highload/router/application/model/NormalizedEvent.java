package ru.highload.router.application.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record NormalizedEvent(
        UUID eventId,
        String source,
        String sourceKey,
        String externalEventId,
        String eventType,
        Instant occurredAt,
        Instant receivedAt,
        String correlationId,
        String aggregateId,
        String payload,
        Map<String, String> metadata,
        int schemaVersion
) {
}
