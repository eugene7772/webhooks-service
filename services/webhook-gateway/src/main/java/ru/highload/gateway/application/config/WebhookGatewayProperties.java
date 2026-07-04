package ru.highload.gateway.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.webhook")
public record WebhookGatewayProperties(
        Duration publishTimeout
) {
}
