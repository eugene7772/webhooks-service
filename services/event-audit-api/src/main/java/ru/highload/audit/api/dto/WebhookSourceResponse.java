package ru.highload.audit.api.dto;

import ru.highload.audit.domain.model.AuthType;
import ru.highload.audit.domain.model.SourceType;
import ru.highload.audit.infrastructure.persistence.WebhookSourceEntity;

import java.time.Instant;
import java.util.UUID;

public record WebhookSourceResponse(
        UUID id,
        String sourceKey,
        String displayName,
        boolean enabled,
        SourceType sourceType,
        AuthType authType,
        String authHeaderName,
        String authPayloadJsonPath,
        String secretReference,
        int rateLimitPerSecond,
        int maxPayloadBytes,
        String externalIdJsonPath,
        Instant createdAt,
        Instant updatedAt,
        long version
) {

    public static WebhookSourceResponse from(WebhookSourceEntity source) {
        return new WebhookSourceResponse(
                source.getId(),
                source.getSourceKey(),
                source.getDisplayName(),
                source.isEnabled(),
                source.getSourceType(),
                source.getAuthType(),
                source.getAuthHeaderName(),
                source.getAuthPayloadJsonPath(),
                source.getSecretReference(),
                source.getRateLimitPerSecond(),
                source.getMaxPayloadBytes(),
                source.getExternalIdJsonPath(),
                source.getCreatedAt(),
                source.getUpdatedAt(),
                source.getVersion()
        );
    }
}
