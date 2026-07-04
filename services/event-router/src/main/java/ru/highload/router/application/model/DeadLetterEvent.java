package ru.highload.router.application.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record DeadLetterEvent(
        UUID deadLetterId,
        RawWebhookEvent event,
        String rawPayload,
        String errorType,
        String errorMessage,
        int attempts,
        Instant failedAt,
        Map<String, String> metadata,
        int schemaVersion
) {
}
