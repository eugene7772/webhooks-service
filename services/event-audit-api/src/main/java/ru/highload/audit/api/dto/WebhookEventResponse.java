package ru.highload.audit.api.dto;

import ru.highload.audit.domain.model.ProcessingStatus;
import ru.highload.audit.infrastructure.persistence.WebhookEventEntity;

import java.time.Instant;
import java.util.UUID;

public record WebhookEventResponse(
        UUID id,
        UUID sourceId,
        String sourceKey,
        String externalEventId,
        String eventType,
        String correlationId,
        Instant occurredAt,
        Instant receivedAt,
        ProcessingStatus status,
        int attemptCount,
        String targetTopic,
        int schemaVersion,
        String payload,
        String metadata,
        String lastErrorCode,
        String lastErrorMessage,
        Instant createdAt,
        Instant updatedAt,
        long version
) {

    public static WebhookEventResponse from(WebhookEventEntity event) {
        return new WebhookEventResponse(
                event.getId(),
                event.getSource().getId(),
                event.getSource().getSourceKey(),
                event.getExternalEventId(),
                event.getEventType(),
                event.getCorrelationId(),
                event.getOccurredAt(),
                event.getReceivedAt(),
                event.getStatus(),
                event.getAttemptCount(),
                event.getTargetTopic(),
                event.getSchemaVersion(),
                event.getPayload(),
                event.getMetadata(),
                event.getLastErrorCode(),
                event.getLastErrorMessage(),
                event.getCreatedAt(),
                event.getUpdatedAt(),
                event.getVersion()
        );
    }
}
