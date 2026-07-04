package ru.highload.audit.infrastructure.kafka.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka.topics")
public record ConfigTopicProperties(
        String sourceConfig,
        String routeConfig,
        String auditEvents,
        String replayCommands
) {
}
