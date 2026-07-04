package ru.highload.router.infrastructure.kafka.config;

import java.util.UUID;

public record RouteConfig(
        UUID id,
        UUID sourceId,
        String sourceKey,
        String eventTypePattern,
        String targetTopic,
        String partitionKeyJsonPath,
        boolean enabled,
        int priority,
        long version
) {
}
