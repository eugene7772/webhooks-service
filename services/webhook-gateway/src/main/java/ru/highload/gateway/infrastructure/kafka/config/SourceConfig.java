package ru.highload.gateway.infrastructure.kafka.config;

import java.util.UUID;

public record SourceConfig(
        UUID id,
        String sourceKey,
        String displayName,
        boolean enabled,
        String sourceType,
        String authType,
        String authHeaderName,
        String authPayloadJsonPath,
        String secretReference,
        int rateLimitPerSecond,
        int maxPayloadBytes,
        String externalIdJsonPath,
        long version
) {
}
