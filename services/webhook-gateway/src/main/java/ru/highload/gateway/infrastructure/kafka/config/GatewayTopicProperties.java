package ru.highload.gateway.infrastructure.kafka.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka.topics")
public record GatewayTopicProperties(
        String sourceConfig,
        String rawWebhooks,
        String auditEvents
) {
}
