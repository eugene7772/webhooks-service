package ru.highload.audit.api.dto;

import ru.highload.audit.infrastructure.persistence.RoutingRuleEntity;

import java.time.Instant;
import java.util.UUID;

public record RoutingRuleResponse(
        UUID id,
        UUID sourceId,
        String sourceKey,
        String eventTypePattern,
        String targetTopic,
        String partitionKeyJsonPath,
        boolean enabled,
        int priority,
        Instant createdAt,
        Instant updatedAt,
        long version
) {

    public static RoutingRuleResponse from(RoutingRuleEntity rule) {
        return new RoutingRuleResponse(
                rule.getId(),
                rule.getSource().getId(),
                rule.getSource().getSourceKey(),
                rule.getEventTypePattern(),
                rule.getTargetTopic(),
                rule.getPartitionKeyJsonPath(),
                rule.isEnabled(),
                rule.getPriority(),
                rule.getCreatedAt(),
                rule.getUpdatedAt(),
                rule.getVersion()
        );
    }
}
