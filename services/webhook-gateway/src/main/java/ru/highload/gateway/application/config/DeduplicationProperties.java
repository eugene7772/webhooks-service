package ru.highload.gateway.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.deduplication")
public record DeduplicationProperties(
        Duration processingTtl,
        Duration publishedTtl
) {
}
