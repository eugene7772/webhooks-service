package ru.highload.router.application.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record RetryWebhookEvent(
        UUID retryId,
        RawWebhookEvent event,
        int attempt,
        Instant notBefore,
        String previousErrorType,
        String previousErrorMessage,
        Map<String, String> metadata,
        int schemaVersion
) {
}
