package ru.highload.audit.infrastructure.kafka.config;

import ru.highload.audit.infrastructure.persistence.RoutingRuleEntity;

import java.util.UUID;

public record RouteConfigEvent(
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

    public static RouteConfigEvent from(RoutingRuleEntity rule) {
        return new RouteConfigEvent(
                rule.getId(),
                rule.getSource().getId(),
                rule.getSource().getSourceKey(),
                rule.getEventTypePattern(),
                rule.getTargetTopic(),
                rule.getPartitionKeyJsonPath(),
                rule.isEnabled(),
                rule.getPriority(),
                rule.getVersion()
        );
    }
}
