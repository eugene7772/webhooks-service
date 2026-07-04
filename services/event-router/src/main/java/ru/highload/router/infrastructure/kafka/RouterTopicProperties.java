package ru.highload.router.infrastructure.kafka;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka.topics")
public record RouterTopicProperties(
        String routeConfig,
        String rawWebhooks,
        String auditEvents,
        String routerRetry1m,
        String routerRetry5m,
        String routerRetry30m,
        String routerDlq,
        String replayCommands
) {
}
