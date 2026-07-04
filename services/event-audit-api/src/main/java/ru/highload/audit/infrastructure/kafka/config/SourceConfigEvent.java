package ru.highload.audit.infrastructure.kafka.config;

import ru.highload.audit.domain.model.AuthType;
import ru.highload.audit.domain.model.SourceType;
import ru.highload.audit.infrastructure.persistence.WebhookSourceEntity;

import java.util.UUID;

public record SourceConfigEvent(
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
        long version
) {

    public static SourceConfigEvent from(WebhookSourceEntity source) {
        return new SourceConfigEvent(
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
                source.getVersion()
        );
    }
}
