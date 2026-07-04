package ru.highload.router.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.router")
public record EventRouterProperties(
        Duration publishTimeout,
        String rawConsumerGroupId,
        int maxAttempts,
        Duration retry1Delay,
        Duration retry2Delay,
        Duration retry3Delay
) {
}
