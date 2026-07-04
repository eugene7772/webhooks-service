package ru.highload.gateway.application.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record RawWebhookEvent(
        UUID eventId,
        String sourceKey,
        String sourceType,
        String externalEventId,
        Instant receivedAt,
        String correlationId,
        String payload,
        Map<String, String> metadata,
        int schemaVersion
) {
}
