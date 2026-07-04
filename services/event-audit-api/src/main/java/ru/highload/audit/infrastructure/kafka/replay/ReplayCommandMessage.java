package ru.highload.audit.infrastructure.kafka.replay;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ReplayCommandMessage(
        UUID replayCommandId,
        UUID originalEventId,
        String sourceKey,
        String sourceType,
        String externalEventId,
        Instant originalReceivedAt,
        String correlationId,
        String payload,
        int replayAttempt,
        Instant requestedAt,
        Map<String, String> metadata,
        int schemaVersion
) {
}
